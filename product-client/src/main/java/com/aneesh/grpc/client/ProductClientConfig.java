package com.aneesh.grpc.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.client.GlobalClientInterceptor;
import org.springframework.grpc.client.ImportGrpcClients;

import com.aneesh.grpc.product.v1.ProductServiceGrpc;

/**
 * Creates one stub of each kind for the "product" virtual target, which resolves to
 * {@code spring.grpc.client.channel.product.target}.
 */
@Configuration(proxyBeanMethods = false)
@ImportGrpcClients(
        target = "product",
        types = {
            ProductServiceGrpc.ProductServiceBlockingStub.class,
            ProductServiceGrpc.ProductServiceStub.class,
            ProductServiceGrpc.ProductServiceFutureStub.class
        })
public class ProductClientConfig {

    /** Adds a bearer token to every call made through any channel. */
    @Bean
    @GlobalClientInterceptor
    BearerTokenInterceptor bearerTokenInterceptor(
            @Value("${product.client.jwt-secret}") String secret) {
        return new BearerTokenInterceptor(DemoTokens.adminToken(secret));
    }
}
