package com.ecommerce.productmanagement;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point of the product catalog service.
 *
 * <p>The service owns products and their prices and publishes every change on {@code products.v1},
 * so inventory, cart and orders keep local copies without calling this service.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class ProductmanagementApplication {

    /**
     * Starts the application.
     *
     * @param args command line arguments passed to Spring Boot
     */
    public static void main(String[] args) {
        SpringApplication.run(ProductmanagementApplication.class, args);
    }
}
