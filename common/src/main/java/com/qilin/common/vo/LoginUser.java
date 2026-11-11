package com.qilin.common.vo;

import lombok.Data;

/**
 * 登录用户（也是 JWT 里携带的信息）
 *
 * 字段刻意保持"少而稳定"：id 用来查库，name/headImg 用来展示，role 用来判权限。
 * 不要往这里加积分、余额这类会变的数据——它们放进 token 后，
 * 用户改了资料不重新登录就一直是旧值。
 */
@Data
public class LoginUser {

    private Long id;
    private String mail;
    private String pwd;
    private String name;
    private String headImg;

    /**
     * 角色：0 = 普通用户，1 = 管理员
     * 用 Integer 而不是 boolean，是为了以后能加"客服""运营"等角色
     */
    private Integer role;

    public boolean isAdmin() {
        return role != null && role == 1;
    }
}
