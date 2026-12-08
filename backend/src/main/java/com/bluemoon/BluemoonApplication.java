package com.bluemoon;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point. It lives in the root package com.bluemoon so that every module
 * (com.bluemoon.auth, com.bluemoon.household, com.bluemoon.fee, ...) is scanned automatically.
 */
@SpringBootApplication
public class BluemoonApplication {
    public static void main(String[] args) {
        SpringApplication.run(BluemoonApplication.class, args);
    }
}
