package com.qilin.user.dto;


import lombok.Data;

import java.util.Date;

/**
 * (User)表实体类
 *
 * @author makejava
 * @since 2026-09-17 13:53:20
 */
@SuppressWarnings("serial")
@Data
public class UserDto {

    //昵称
    private String name;
    //密码
    private String pwd;
    //头像
    private String headImg;
    //用户签名
    private String slogan;
    //0表示女，1表示男
    private Integer sex;
    //积分
    private Integer points;

    private Date createTime;
    //邮箱
    private String mail;
    //QQ 邮箱验证码
    private String verificationCode;
}

