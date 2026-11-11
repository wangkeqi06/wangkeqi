package com.qilin.common.exception;

import com.qilin.common.constants.BizCodeEnum;
import lombok.Data;

@Data
public class BizException extends RuntimeException{

    private int code;
    private String message;

    public BizException(int code, String message){
        this.code = code;
        this.message = message;
    }

    public BizException(BizCodeEnum bizCodeEnum){

        this.code = bizCodeEnum.getCode();
        this.message = bizCodeEnum.getMessage();
    }

}
