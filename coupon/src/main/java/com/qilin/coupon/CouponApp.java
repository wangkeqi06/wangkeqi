package com.qilin.coupon;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@EnableFeignClients
@SpringBootApplication
public class CouponApp {

    public static void main(String[] args) {
        SpringApplication.run(CouponApp.class, args);
    }
}
