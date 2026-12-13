package com.aneesh.grpc.hello;

import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.client.ImportGrpcClients;

import com.aneesh.grpc.hello.v1.HelloServiceGrpc;

/**
 * Client side: generates a stub bean for each listed type. The target is a
 * virtual name resolved through {@code spring.grpc.client.channel.hello.target}.
 */
@Configuration(proxyBeanMethods = false)
@ImportGrpcClients(
        target = "hello",
        types = HelloServiceGrpc.HelloServiceBlockingStub.class)
public class HelloClientConfig {
}
