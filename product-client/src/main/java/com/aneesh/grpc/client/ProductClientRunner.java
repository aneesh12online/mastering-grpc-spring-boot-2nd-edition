package com.aneesh.grpc.client;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/** Runs the demo once at startup and prints the result. */
@Component
public class ProductClientRunner implements CommandLineRunner {

    private final ProductDemo demo;

    public ProductClientRunner(ProductDemo demo) {
        this.demo = demo;
    }

    @Override
    public void run(String... args) {
        demo.run().forEach(System.out::println);
    }
}
