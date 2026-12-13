package com.aneesh.grpc.product.grpc;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.boot.grpc.server.autoconfigure.GrpcServerExecutorProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Runs gRPC handlers on virtual threads. Boot does not supply a gRPC executor, so
 * {@code spring.threads.virtual.enabled} alone would leave grpc-java's own pool in place.
 */
@Configuration(proxyBeanMethods = false)
class GrpcExecutorConfig {

    @Bean(destroyMethod = "close")
    ExecutorService grpcHandlerExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }

    @Bean
    GrpcServerExecutorProvider grpcServerExecutorProvider(
            ExecutorService grpcHandlerExecutor) {
        return () -> grpcHandlerExecutor;
    }
}
