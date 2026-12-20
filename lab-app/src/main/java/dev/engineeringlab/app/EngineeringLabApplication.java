package dev.engineeringlab.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "dev.engineeringlab")
public class EngineeringLabApplication {
    public static void main(String[] args) {
        SpringApplication.run(EngineeringLabApplication.class, args);
    }
}
