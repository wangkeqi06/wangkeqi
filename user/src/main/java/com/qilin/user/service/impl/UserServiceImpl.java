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
import com.qilin.user.dao.UserDao;
import com.qilin.user.dto.UserDto;
import com.qilin.user.entity.User;
import com.qilin.user.security.PasswordHasher;
import com.qilin.user.service.UserService;
import com.qilin.user.vo.UserVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.concurrent.TimeUnit;

import static com.qilin.common.constants.BizCodeEnum.*;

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

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private UserDao userDao;

    @Autowired
    private PasswordHasher passwordHasher;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 邮箱格式正则
     */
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

        // ===== 2. 查重：同一个邮箱只能注册一次 =====
        LambdaQueryWrapper<User> mailWrapper = Wrappers.lambdaQuery(User.class);
        mailWrapper.eq(User::getMail, userDto.getMail());
        if (userDao.selectCount(mailWrapper) > 0) {
            return JsonData.error(ACCOUNT_REPEAT);
        }

        // ===== 3. 密码哈希 =====
        String encryptedPwd = passwordHasher.encode(userDto.getPwd());

        // ===== 4. 组装实体并入库 =====
        User user = new User();
        user.setMail(userDto.getMail());
        user.setName(StrUtil.isBlank(userDto.getName())
                ? StrUtil.subBefore(userDto.getMail(), "@", false)   // 没填昵称就用邮箱前缀
                : userDto.getName());
        user.setPwd(encryptedPwd);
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
     * 流程：查锁定 -> 用邮箱查用户 -> 用同样的盐算密码 -> 比对 -> 签发 token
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

        String mail = loginUser.getMail();
        // 0. 先看这个邮箱是不是已经被锁了
        if (Boolean.TRUE.equals(redisTemplate.hasKey(LOGIN_LOCK_KEY + mail))) {
            return JsonData.error(ACCOUNT_LOCKED);
        }

        LambdaQueryWrapper<User> wrapper = Wrappers.lambdaQuery(User.class);
        wrapper.eq(User::getMail, mail);
        User user = userDao.selectOne(wrapper);

        // 用户不存在和密码错误返回同一个提示，避免别人用这个接口探测"哪些邮箱注册过"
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

        // 旧账号首次成功登录后自动升级为 BCrypt，用户无感知。
        if (passwordHasher.needsUpgrade(user.getPwd())
                && passwordHasher.isBcryptInputSupported(loginUser.getPwd())) {
            String upgraded = passwordHasher.encode(loginUser.getPwd());
            update(new LambdaUpdateWrapper<User>()
                    .eq(User::getId, user.getId())
                    .set(User::getPwd, upgraded)
                    .set(User::getSecret, null));
            user.setPwd(upgraded);
            user.setSecret(null);
        }

        // 登录成功：清掉失败计数
        redisTemplate.delete(LOGIN_FAIL_KEY + mail);

        // 签发 token 用的是"数据库里查出来的用户"，不能用前端传进来的对象，
        // 否则 token 里的 name/headImg/role 都是空的
        LoginUser tokenUser = new LoginUser();
        tokenUser.setId(user.getId());
        tokenUser.setMail(user.getMail());
        tokenUser.setName(user.getName());
        tokenUser.setHeadImg(user.getHeadImg());
        tokenUser.setRole(user.getRole() == null ? 0 : user.getRole());

        String token = JWTUtil.geneJsonWebToken(tokenUser);
        recordLoginAudit(user.getId(), mail, true, "登录成功");
        return JsonData.ok(token);
    }

    /**
     * 记一次登录失败；达到阈值就锁定
     *
     * @return 达到阈值时返回"被锁定"的错误；否则 null（调用方返回"密码错误"）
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
        if (user == null) {
            return null;
        }
        UserVo userVo = new UserVo();
        BeanUtils.copyProperties(user, userVo);
        return userVo;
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
     * JWT 无状态，服务端没法"删掉"一个 token，只能把它记进黑名单，
     * 让拦截器在过期前也拒绝它。
     */
    @Override
    public JsonData logout(String token) {
        if (StrUtil.isBlank(token)) {
            return JsonData.ok();
        }
        long remain = JWTUtil.remainSeconds(token);
        TokenStore.blacklist(token, remain);
        return JsonData.ok("已退出登录");
    }

}
