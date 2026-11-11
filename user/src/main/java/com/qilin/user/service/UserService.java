package com.qilin.user.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.qilin.common.utils.JsonData;
import com.qilin.common.vo.LoginUser;
import com.qilin.user.dto.UserDto;
import com.qilin.user.entity.User;
import com.qilin.user.vo.UserVo;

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
}
