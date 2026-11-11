package com.qilin.user;

import com.qilin.common.config.JwtConfig;
import com.qilin.common.config.JwtProperties;
import com.qilin.common.config.RedisConfig;
import com.qilin.common.utils.TokenStore;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

/**
 * Hello world!
 *
 */
@SpringBootApplication
@ComponentScan(basePackages = {"com.qilin.user", "com.qilin.common.interceptors"})
@Import({RedisConfig.class, JwtProperties.class, JwtConfig.class, TokenStore.class})
@MapperScan(basePackages = "com.qilin.user.dao")
public class UserApp
{
    public static void main( String[] args )
    {


        SpringApplication.run(UserApp.class,args);
    }
}
