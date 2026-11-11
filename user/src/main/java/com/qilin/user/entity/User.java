package com.qilin.user.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/**
 * (User)表实体类
 */
@SuppressWarnings("serial")
@Data
@TableName("`user`")
public class User {

    private Long id;
    //昵称
    private String name;
    //密码（密文，不是明文）
    private String pwd;
    //头像
    private String headImg;
    //用户签名
    private String slogan;
    //0表示女，1表示男
    private Integer sex;
    //积分
    private Integer points;
    //注册时间
    private Date createTime;
    //邮箱（登录账号）
    private String mail;
    //盐，用于个人敏感信息处理
    private String secret;
    //角色：0 普通用户，1 管理员
    private Integer role;
    //账号状态：1 正常，0 已注销
    private Integer status;
    private Date updateTime;
    private Date deleteTime;

}
