package com.aneesh.grpc.hello;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/** Calls the server once at startup so the running app shows a round trip. */
@Component
public class HelloStartupRunner implements CommandLineRunner {

    private final HelloClient client;

    public HelloStartupRunner(HelloClient client) {
        this.client = client;
    }

    @Override
    public void run(String... args) {
        System.out.println(client.greet("gRPC"));
    }
}
