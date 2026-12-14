package com.example.wealthserver;

import org.springframework.boot.SpringApplication;

public class TestWealthServerApplication {

    public static void main(String[] args) {
        SpringApplication.from(WealthServerApplication::main).with(TestcontainersConfiguration.class).run(args);
    }

}
