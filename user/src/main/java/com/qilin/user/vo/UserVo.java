package com.qilin.user.vo;

import lombok.Data;

import java.util.Date;

/**
 * 用户信息展示对象，屏蔽密码等敏感信息
 */
@Data
public class UserVo {

    private Long id;
    //昵称
    private String name;
    //头像
    private String headImg;
    //用户签名
    private String slogan;
    //0表示女，1表示男
    private Integer sex;
    //积分
    private Integer points;
    //角色：0 普通用户，1 管理员（前端据此决定是否显示"后台管理"入口）
    private Integer role;

    private Date createTime;
    //邮箱
    private String mail;
    private Integer status;
    private Date updateTime;
}
