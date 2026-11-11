package com.qilin.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@EnableFeignClients
@SpringBootApplication
public class AiApp {

    public static void main(String[] args) {
        SpringApplication.run(AiApp.class, args);
    }
}
