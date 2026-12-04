package com.khmercardarena.khmercardarena;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.khmercardarena.khmercardarena.common.DatabaseUrlSupport;

@SpringBootApplication
public class KhmerCardArenaApplication {

    public static void main(String[] args) {
        DatabaseUrlSupport.applyIfPresent();
        SpringApplication.run(KhmerCardArenaApplication.class, args);
    }

}
