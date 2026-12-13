package com.aneesh.grpc.product.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.aneesh.grpc.product.service.ProductCommand;
import com.aneesh.grpc.product.service.ProductService;

/**
 * Runs the service against a real PostgreSQL 16 container. Skipped when Docker is not
 * available (disabledWithoutDocker), so the normal build never needs Docker.
 */
@SpringBootTest
@AutoConfigureTestGrpcTransport
@ActiveProfiles("postgres")
@Testcontainers(disabledWithoutDocker = true)
class ProductPostgresTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    ProductService service;

    @Test
    void createReadListAndDeleteThroughPostgres() {
        String category = "pg-" + UUID.randomUUID();
        ProductEntity created = service.create(
                new ProductCommand("Cable", "USB-C 2m", 1500, category));

        assertThat(created.getId()).isPositive();
        assertThat(service.get(created.getId()).getName()).isEqualTo("Cable");
        assertThat(service.list(category, 0, 10).getTotalElements()).isEqualTo(1);

        service.delete(created.getId());
        assertThat(service.list(category, 0, 10).getTotalElements()).isZero();
    }
}
