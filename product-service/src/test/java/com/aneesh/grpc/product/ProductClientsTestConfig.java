package com.aneesh.grpc.product;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.grpc.client.ImportGrpcClients;

import com.aneesh.grpc.product.v1.ProductServiceGrpc;

@TestConfiguration(proxyBeanMethods = false)
@ImportGrpcClients(
        target = "product",
        types = {
            ProductServiceGrpc.ProductServiceBlockingStub.class,
            ProductServiceGrpc.ProductServiceStub.class,
            ProductServiceGrpc.ProductServiceFutureStub.class
        })
public class ProductClientsTestConfig {

    @Bean
    TestTokens testTokens(@Value("${product.security.jwt-secret}") String secret) {
        return new TestTokens(secret);
    }
}
