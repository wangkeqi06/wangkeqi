package com.qilin.seckill;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@EnableFeignClients
@SpringBootApplication
public class SeckillApp {

    public static void main(String[] args) {
        SpringApplication.run(SeckillApp.class, args);
    }
}
