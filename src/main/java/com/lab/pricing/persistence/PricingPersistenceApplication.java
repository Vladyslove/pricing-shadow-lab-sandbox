package com.lab.pricing.persistence;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.lab.pricing")
public class PricingPersistenceApplication {

    public static void main(String[] args) {
        SpringApplication.run(PricingPersistenceApplication.class, args);
    }
}
