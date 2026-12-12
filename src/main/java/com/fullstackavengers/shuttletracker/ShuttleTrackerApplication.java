package com.fullstackavengers.shuttletracker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ShuttleTrackerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ShuttleTrackerApplication.class, args);
    }
}
