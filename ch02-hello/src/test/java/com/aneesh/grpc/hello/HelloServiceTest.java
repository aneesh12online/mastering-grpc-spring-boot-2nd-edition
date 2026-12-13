package com.aneesh.grpc.hello;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Starts the real Spring context. The test transport replaces the network
 * channel with an in-process one, so no port is opened.
 */
@SpringBootTest
@AutoConfigureTestGrpcTransport
class HelloServiceTest {

    @Autowired
    HelloClient client;

    @Test
    void sayHelloReturnsGreeting() {
        assertThat(client.greet("Aneesh")).isEqualTo("Hello, Aneesh!");
    }

    @Test
    void blankNameFallsBackToWorld() {
        assertThat(client.greet("")).isEqualTo("Hello, world!");
    }
}
