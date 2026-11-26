package com.qilin.user.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.qilin.common.utils.JsonData;
import com.qilin.common.vo.LoginUser;
import com.qilin.user.dto.UserDto;
import com.qilin.user.dto.AdminStatusRequest;
import com.qilin.user.dto.AdminRoleRequest;
import com.qilin.user.dto.BindEmailRequest;
import com.qilin.user.dto.PasswordChangeRequest;
import com.qilin.user.dto.PasswordResetRequest;
import com.qilin.user.dto.ProfileUpdateRequest;
import com.qilin.user.entity.User;
import com.qilin.user.vo.UserVo;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * (User)表服务接口
 */
public interface UserService extends IService<User> {

    JsonData register(UserDto userDto);

    //登录成功，
    JsonData login(LoginUser loginUser);

    UserVo info();

    /**
     * 退出登录：把当前 token 加入黑名单
     */
    JsonData logout(String token);

    JsonData requestEmailCode(String mail, String scene);

    JsonData resetPassword(PasswordResetRequest request);

    JsonData changePassword(PasswordChangeRequest request);

    JsonData updateProfile(ProfileUpdateRequest request);

    JsonData updateAvatar(MultipartFile file);

    JsonData bindEmail(BindEmailRequest request);

    List<UserVo> adminUsers(String keyword, Integer status);

    JsonData updateUserStatus(AdminStatusRequest request, Long operatorId);

    JsonData updateUserRole(AdminRoleRequest request, Long operatorId);
}
