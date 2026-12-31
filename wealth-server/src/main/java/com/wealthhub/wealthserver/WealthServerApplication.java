package com.wealthhub.wealthserver;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class WealthServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(WealthServerApplication.class, args);
    }

}
