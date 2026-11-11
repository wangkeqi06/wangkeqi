package com.qilin.common.utils;


import com.qilin.common.constants.BizCodeEnum;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


/**
 * 全局响应对象
 */
@Data  //getter  setter  hashcode  equals
@AllArgsConstructor //有参构造
@NoArgsConstructor //无参构造
public class JsonData {

    //业务状态码
    private int code=200;

    private String msg;

    private Object data;

    //成功
    public static JsonData ok(){
        return new JsonData(200, "success", null);
    }

    //成功,返回数据
    public static JsonData ok(Object data){
        return new JsonData(200, "success", data);
    }

    //失败
    //比如，登录失败，重新登录  500
    //比如，参数错误，提示用户  400
    public static JsonData error(int code,String msg){
        return new JsonData(code, msg, null);
    }

    public static JsonData error(BizCodeEnum bizCodeEnum){
        return new JsonData(bizCodeEnum.getCode(), bizCodeEnum.getMessage(),null);
    }


}
