package com.bluemoon;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Điểm khởi động. Đặt ở package gốc com.bluemoon để Spring tự quét mọi module
 * (com.bluemoon.auth, com.bluemoon.resident, com.bluemoon.fee, ...).
 */
@SpringBootApplication
public class BluemoonApplication {
    public static void main(String[] args) {
        SpringApplication.run(BluemoonApplication.class, args);
    }
}
