package com.staffapp.housekeeping;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class HousekeepingApplication {

    public static void main(String[] args) {
        SpringApplication.run(HousekeepingApplication.class, args);
    }

    /**
     * The clock of the application, so that a test can control the time if it needs to.
     */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
