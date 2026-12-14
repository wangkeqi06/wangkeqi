package com.qilin.user.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.qilin.common.utils.CommonUtil;
import com.qilin.common.utils.JWTUtil;
import com.qilin.common.utils.JsonData;
import com.qilin.common.utils.LoginUserHolder;
import com.qilin.common.utils.TokenStore;
import com.qilin.common.vo.LoginUser;
import com.qilin.common.exception.BizException;
import com.qilin.user.config.MailProperties;
import com.qilin.user.dao.UserDao;
import com.qilin.user.dto.AdminRoleRequest;
import com.qilin.user.dto.AdminStatusRequest;
import com.qilin.user.dto.BindEmailRequest;
import com.qilin.user.dto.PasswordChangeRequest;
import com.qilin.user.dto.PasswordResetRequest;
import com.qilin.user.dto.ProfileUpdateRequest;
import com.qilin.user.dto.UserDto;
import com.qilin.user.entity.User;
import com.qilin.user.security.PasswordHasher;
import com.qilin.user.service.AvatarStorageService;
import com.qilin.user.service.UserService;
import com.qilin.user.service.VerificationCodeService;
import com.qilin.user.vo.UserVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static com.qilin.common.constants.BizCodeEnum.ACCOUNT_LOCKED;
import static com.qilin.common.constants.BizCodeEnum.ACCOUNT_PWD_ERROR;
import static com.qilin.common.constants.BizCodeEnum.ACCOUNT_REPEAT;
import static com.qilin.common.constants.BizCodeEnum.MAIL_ERROR;

/**
 * (User)表服务实现类
 */
@Slf4j
@Service("userService")
public class UserServiceImpl extends ServiceImpl<UserDao, User> implements UserService {

    /** 登录失败次数：同一个邮箱 10 分钟内错 5 次就锁 10 分钟 */
    private static final int MAX_LOGIN_FAIL = 5;
    /** 失败计数的窗口（分钟） */
    private static final long LOGIN_FAIL_WINDOW_MINUTES = 10;
    private static final String LOGIN_FAIL_KEY = "login:fail:";
    private static final String LOGIN_LOCK_KEY = "login:lock:";
    private static final int ROLE_ADMIN = 1;
    private static final int STATUS_ENABLED = 1;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private UserDao userDao;

    @Autowired
    private PasswordHasher passwordHasher;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private VerificationCodeService verificationCodeService;

    @Autowired
    private AvatarStorageService avatarStorageService;

    @Autowired
    private MailProperties mailProperties;

    /**
     * 注册
     *
     * 基础链路：校验参数 -> 查重 -> 密码哈希 -> 入库
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public JsonData register(UserDto userDto) {
        // ===== 1. 校验参数 =====
        if (userDto == null || StrUtil.isBlank(userDto.getMail())
                || StrUtil.isBlank(userDto.getPwd())) {
            return JsonData.error(400, "注册参数不完整");
        }
        if (!CommonUtil.isValidMail(userDto.getMail())) {
            return JsonData.error(MAIL_ERROR);
        }
        if (userDto.getPwd().length() < 8 || !passwordHasher.isBcryptInputSupported(userDto.getPwd())) {
            return JsonData.error(400, "密码至少 8 位，且不能超过 72 个 UTF-8 字节");
        }
        if (mailProperties.isRequireVerification()) {
            verificationCodeService.verifyAndConsume(userDto.getMail(), "REGISTER", userDto.getVerificationCode());
        }
        userDto.setMail(userDto.getMail().trim().toLowerCase(Locale.ROOT));

        // ===== 2. 查重：同一个邮箱只能注册一次 =====
        if (userDao.selectCount(Wrappers.lambdaQuery(User.class).eq(User::getMail, userDto.getMail())) > 0) {
            return JsonData.error(ACCOUNT_REPEAT);
        }

        // ===== 3. 组装实体并入库（密码哈希） =====
        User user = new User();
        user.setMail(userDto.getMail());
        user.setName(StrUtil.isBlank(userDto.getName())
                ? StrUtil.subBefore(userDto.getMail(), "@", false)   // 没填昵称就用邮箱前缀
                : userDto.getName());
        user.setPwd(passwordHasher.encode(userDto.getPwd()));
        user.setSecret(null);
        user.setHeadImg(userDto.getHeadImg());
        user.setSlogan(userDto.getSlogan());
        user.setSex(userDto.getSex());
        // 积分由服务端初始化，不听前端的
        user.setPoints(0);
        // 新注册的一律是普通用户，管理员只能由运维在数据库里改
        user.setRole(0);
        user.setCreateTime(new Date());

        try {
            save(user);
        } catch (DuplicateKeyException e) {
            // 两个请求同时注册同一个邮箱时，靠唯一索引兜底
            log.warn("邮箱重复注册: {}", userDto.getMail());
            return JsonData.error(ACCOUNT_REPEAT);
        }

        return JsonData.ok("注册成功");
    }

    /**
     * 登录
     *
     * 流程：查锁定 -> 用邮箱查用户 -> 比对密码 -> 签发 token
     *
     * 防爆破：同一个邮箱连续输错 5 次，锁 10 分钟。
     * 为什么按邮箱锁而不是按 IP 锁？因为攻击者可以换 IP，
     * 但通常针对的是某个具体账号；两者结合更严谨（这里先做账号维度）。
     */
    @Override
    public JsonData login(LoginUser loginUser) {
        if (loginUser == null || StrUtil.isBlank(loginUser.getMail()) || StrUtil.isBlank(loginUser.getPwd())) {
            return JsonData.error(400, "账号或者密码不能为空");
        }

        // 归一化：库里 mail 是 utf8mb4_0900_ai_ci（不区分大小写），但 Redis 的失败计数
        // 与锁定 key 是区分大小写的。不归一化的话，攻击者换个大小写就能拿到另一份 5 次
        // 尝试额度，锁定形同虚设；用户自己换大小写也能绕过锁定继续登录。
        String mail = loginUser.getMail().trim().toLowerCase(Locale.ROOT);
        // 0. 先看这个邮箱是不是已经被锁了
        if (Boolean.TRUE.equals(redisTemplate.hasKey(LOGIN_LOCK_KEY + mail))) {
            return JsonData.error(ACCOUNT_LOCKED);
        }

        // 登录按归一化后的邮箱匹配，与注册写入保持一致的规范化
        User user = userDao.selectOne(Wrappers.lambdaQuery(User.class).eq(User::getMail, mail));

        // 用户不存在和密码错误返回同一个提示，避免别人用这个接口探测“哪些邮箱注册过”
        if (user == null) {
            recordLoginFail(mail);
            return JsonData.error(ACCOUNT_PWD_ERROR);
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            recordLoginAudit(user.getId(), mail, false, "账号已注销");
            return JsonData.error(400, "账号已注销");
        }
        if (!passwordHasher.matches(loginUser.getPwd(), user.getPwd(), user.getSecret())) {
            JsonData fail = recordLoginFail(mail);
            return fail != null ? fail : JsonData.error(ACCOUNT_PWD_ERROR);
        }

        upgradePasswordIfNeeded(user, loginUser.getPwd());

        // 登录成功：清掉失败计数
        redisTemplate.delete(LOGIN_FAIL_KEY + mail);

        String token = JWTUtil.geneJsonWebToken(toLoginUser(user));
        recordLoginAudit(user.getId(), mail, true, "登录成功");
        return JsonData.ok(token);
    }

    /**
     * 旧账号首次成功登录后自动升级为 BCrypt，用户无感知。
     */
    private void upgradePasswordIfNeeded(User user, String rawPassword) {
        if (!passwordHasher.needsUpgrade(user.getPwd()) || !passwordHasher.isBcryptInputSupported(rawPassword)) {
            return;
        }
        String upgraded = passwordHasher.encode(rawPassword);
        update(new LambdaUpdateWrapper<User>()
                .eq(User::getId, user.getId())
                .set(User::getPwd, upgraded)
                .set(User::getSecret, null));
        user.setPwd(upgraded);
        user.setSecret(null);
    }

    /**
     * 签发 token 用的是“数据库里查出来的用户”，不能用前端传进来的对象，
     * 否则 token 里的 name/headImg/role 都是空的。
     */
    private LoginUser toLoginUser(User user) {
        LoginUser tokenUser = new LoginUser();
        tokenUser.setId(user.getId());
        tokenUser.setMail(user.getMail());
        tokenUser.setName(user.getName());
        tokenUser.setHeadImg(user.getHeadImg());
        tokenUser.setRole(user.getRole() == null ? 0 : user.getRole());
        return tokenUser;
    }

    /**
     * 记一次登录失败；达到阈值就锁定
     *
     * @return 达到阈值时返回“被锁定”的错误；否则 null（调用方返回“密码错误”）
     */
    private JsonData recordLoginFail(String mail) {
        String failKey = LOGIN_FAIL_KEY + mail;
        Long times = redisTemplate.opsForValue().increment(failKey);
        if (times != null && times == 1L) {
            // 第一次失败时设置窗口，之后每次失败不重置窗口（否则攻击者可以慢慢试）
            redisTemplate.expire(failKey, LOGIN_FAIL_WINDOW_MINUTES, TimeUnit.MINUTES);
        }
        if (times != null && times >= MAX_LOGIN_FAIL) {
            redisTemplate.opsForValue().set(LOGIN_LOCK_KEY + mail, "1",
                    LOGIN_FAIL_WINDOW_MINUTES, TimeUnit.MINUTES);
            redisTemplate.delete(failKey);
            log.warn("账号 {} 连续登录失败 {} 次，锁定 {} 分钟", mail, times, LOGIN_FAIL_WINDOW_MINUTES);
            return JsonData.error(ACCOUNT_LOCKED);
        }
        return null;
    }

    /**
     * 获取当前登录用户的信息
     */
    @Override
    public UserVo info() {
        LoginUser loginUser = LoginUserHolder.get();
        if (loginUser == null) {
            return null;
        }
        User user = getById(loginUser.getId());
        return user == null ? null : toVo(user);
    }

    private void recordLoginAudit(Long userId, String mail, boolean success, String message) {
        try {
            jdbcTemplate.update(
                    "INSERT INTO user_login_audit(user_id, mail, success, message) VALUES (?, ?, ?, ?)",
                    userId, mail, success ? 1 : 0, message);
        } catch (Exception e) {
            log.warn("登录审计写入失败 mail={}", mail);
        }
    }

    /**
     * 退出登录
     *
     * JWT 无状态，服务端没法“删掉”一个 token，只能把它记进黑名单，
     * 让拦截器在过期前也拒绝它。
     */
    @Override
    public JsonData logout(String token) {
        if (StrUtil.isBlank(token)) {
            return JsonData.ok();
        }
        TokenStore.blacklist(token, JWTUtil.remainSeconds(token));
        return JsonData.ok("已退出登录");
    }

    @Override
    public JsonData requestEmailCode(String mail, String scene) {
        return JsonData.ok(verificationCodeService.send(mail, scene));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public JsonData resetPassword(PasswordResetRequest request) {
        if (request == null || StrUtil.isBlank(request.getMail())
                || StrUtil.isBlank(request.getNewPassword())) {
            throw new BizException(400, "重置密码参数不完整");
        }
        assertPassword(request.getNewPassword());
        verificationCodeService.verifyAndConsume(request.getMail(), "RESET_PASSWORD", request.getCode());
        User user = findByMail(request.getMail());
        if (user == null) {
            return JsonData.ok("如果该邮箱已注册，密码将完成重置");
        }
        updatePassword(user, request.getNewPassword(), "邮箱验证码重置密码");
        return JsonData.ok("密码已重置，请重新登录");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public JsonData changePassword(PasswordChangeRequest request) {
        if (request == null || StrUtil.isBlank(request.getOldPassword())
                || StrUtil.isBlank(request.getNewPassword())) {
            throw new BizException(400, "修改密码参数不完整");
        }
        assertPassword(request.getNewPassword());
        User user = currentUser();
        if (!passwordHasher.matches(request.getOldPassword(), user.getPwd(), user.getSecret())) {
            throw new BizException(400, "原密码不正确");
        }
        if (passwordHasher.matches(request.getNewPassword(), user.getPwd(), user.getSecret())) {
            throw new BizException(400, "新密码不能与原密码相同");
        }
        updatePassword(user, request.getNewPassword(), "用户主动修改密码");
        return JsonData.ok("密码已修改，请重新登录");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public JsonData updateProfile(ProfileUpdateRequest request) {
        if (request == null) {
            throw new BizException(400, "资料不能为空");
        }
        User user = currentUser();
        if (request.getName() != null) {
            String name = request.getName().trim();
            if (name.length() < 2 || name.length() > 32) {
                throw new BizException(400, "昵称长度应为 2-32 个字符");
            }
            user.setName(name);
        }
        if (request.getSlogan() != null) {
            if (request.getSlogan().length() > 255) {
                throw new BizException(400, "个性签名不能超过 255 个字符");
            }
            user.setSlogan(request.getSlogan().trim());
        }
        if (request.getSex() != null) {
            if (request.getSex() != 0 && request.getSex() != 1) {
                throw new BizException(400, "性别参数不正确");
            }
            user.setSex(request.getSex());
        }
        user.setUpdateTime(new Date());
        updateById(user);
        auditProfile(user.getId(), user.getId(), "UPDATE_PROFILE", "用户修改个人资料");
        return JsonData.ok(toVo(user));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public JsonData updateAvatar(MultipartFile file) {
        Long userId = currentUserId();
        String url = avatarStorageService.storeAvatar(userId, file);
        User user = getById(userId);
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        user.setHeadImg(url);
        user.setUpdateTime(new Date());
        updateById(user);
        auditProfile(userId, userId, "UPDATE_AVATAR", url);
        return JsonData.ok(url);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public JsonData bindEmail(BindEmailRequest request) {
        if (request == null || StrUtil.isBlank(request.getMail())
                || StrUtil.isBlank(request.getPassword())) {
            throw new BizException(400, "绑定邮箱参数不完整");
        }
        User user = currentUser();
        if (!passwordHasher.matches(request.getPassword(), user.getPwd(), user.getSecret())) {
            throw new BizException(400, "登录密码不正确");
        }
        String newMail = request.getMail().trim().toLowerCase(Locale.ROOT);
        if (newMail.equalsIgnoreCase(user.getMail())) {
            throw new BizException(400, "新邮箱与当前邮箱相同");
        }
        if (findByMail(newMail) != null) {
            throw new BizException(ACCOUNT_REPEAT);
        }
        verificationCodeService.verifyAndConsume(newMail, "BIND_EMAIL", request.getCode());
        user.setMail(newMail);
        user.setUpdateTime(new Date());
        updateById(user);
        TokenStore.revokeUserTokens(user.getId());
        auditProfile(user.getId(), user.getId(), "BIND_EMAIL", "更换登录邮箱并要求重新登录");
        return JsonData.ok("邮箱已更新，请重新登录");
    }

    @Override
    public List<UserVo> adminUsers(String keyword, Integer status) {
        LambdaQueryWrapper<User> wrapper = Wrappers.lambdaQuery(User.class);
        if (StrUtil.isNotBlank(keyword)) {
            String value = keyword.trim();
            wrapper.and(query -> query.like(User::getMail, value).or().like(User::getName, value));
        }
        if (status != null) {
            wrapper.eq(User::getStatus, status);
        }
        wrapper.orderByDesc(User::getCreateTime).last("LIMIT 200");
        return list(wrapper).stream().map(this::toVo).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public JsonData updateUserStatus(AdminStatusRequest request, Long operatorId) {
        if (request == null || request.getUserId() == null
                || (request.getStatus() != 0 && request.getStatus() != 1)) {
            throw new BizException(400, "用户状态参数不正确");
        }
        if (request.getUserId().equals(operatorId) && request.getStatus() == 0) {
            throw new BizException(400, "管理员不能禁用自己");
        }
        User target = getById(request.getUserId());
        if (target == null) {
            throw new BizException(404, "用户不存在");
        }
        if (isActiveAdmin(target) && request.getStatus() == 0 && countActiveAdmins() <= 1) {
            throw new BizException(400, "不能禁用最后一个可用管理员");
        }
        target.setStatus(request.getStatus());
        target.setUpdateTime(new Date());
        updateById(target);
        if (request.getStatus() == 0) {
            TokenStore.revokeUserTokens(target.getId());
        }
        auditProfile(target.getId(), operatorId, "ADMIN_STATUS", request.getReason());
        return JsonData.ok();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public JsonData updateUserRole(AdminRoleRequest request, Long operatorId) {
        if (request == null || request.getUserId() == null || request.getRole() == null
                || request.getRole() < 0 || request.getRole() > 2) {
            throw new BizException(400, "角色参数不正确");
        }
        User target = getById(request.getUserId());
        if (target == null) {
            throw new BizException(404, "用户不存在");
        }
        if (isActiveAdmin(target) && request.getRole() != ROLE_ADMIN && countActiveAdmins() <= 1) {
            throw new BizException(400, "不能降级最后一个可用管理员");
        }
        target.setRole(request.getRole());
        target.setUpdateTime(new Date());
        updateById(target);
        TokenStore.revokeUserTokens(target.getId());
        auditProfile(target.getId(), operatorId, "ADMIN_ROLE",
                "角色调整为 " + request.getRole() + "；" + StrUtil.blankToDefault(request.getReason(), ""));
        return JsonData.ok();
    }

    /** 是否为管理员角色的账号——禁用/降级前的“最后一个管理员”保护共用此判断。 */
    private boolean isActiveAdmin(User user) {
        return user.getRole() != null && user.getRole() == ROLE_ADMIN;
    }

    private Long countActiveAdmins() {
        return userDao.selectCount(Wrappers.lambdaQuery(User.class)
                .eq(User::getRole, ROLE_ADMIN).eq(User::getStatus, STATUS_ENABLED));
    }

    private void updatePassword(User user, String newPassword, String action) {
        assertPassword(newPassword);
        user.setPwd(passwordHasher.encode(newPassword));
        user.setSecret(null);
        user.setUpdateTime(new Date());
        updateById(user);
        TokenStore.revokeUserTokens(user.getId());
        auditProfile(user.getId(), user.getId(), "UPDATE_PASSWORD", action);
    }

    private void assertPassword(String password) {
        if (password == null || password.length() < 8 || !passwordHasher.isBcryptInputSupported(password)) {
            throw new BizException(400, "密码至少 8 位，且不能超过 72 个 UTF-8 字节");
        }
    }

    private User findByMail(String mail) {
        if (mail == null) {
            return null;
        }
        return userDao.selectOne(Wrappers.lambdaQuery(User.class)
                .eq(User::getMail, mail.trim().toLowerCase(Locale.ROOT)));
    }

    private Long currentUserId() {
        LoginUser user = LoginUserHolder.get();
        if (user == null || user.getId() == null) {
            throw new BizException(401, "请先登录");
        }
        return user.getId();
    }

    /** 当前登录用户实体，不存在即抛 404（改资料 / 改密码 / 换邮箱共用）。 */
    private User currentUser() {
        User user = getById(currentUserId());
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        return user;
    }

    private void auditProfile(Long userId, Long operatorId, String action, String detail) {
        try {
            jdbcTemplate.update(
                    "INSERT INTO user_profile_audit(user_id, operator_id, action, detail) VALUES (?, ?, ?, ?)",
                    userId, operatorId, action, StrUtil.maxLength(detail, 500));
        } catch (Exception e) {
            log.warn("用户资料审计写入失败 userId={}, action={}", userId, action);
        }
    }

    private UserVo toVo(User user) {
        UserVo vo = new UserVo();
        BeanUtils.copyProperties(user, vo);
        return vo;
    }

}