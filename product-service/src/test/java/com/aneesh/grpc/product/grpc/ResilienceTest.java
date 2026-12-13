package com.aneesh.grpc.product.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.TimeUnit;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.test.context.TestPropertySource;

import com.aneesh.grpc.product.ProductClientsTestConfig;
import com.aneesh.grpc.product.TestTokens;
import com.aneesh.grpc.product.v1.GetProductRequest;
import com.aneesh.grpc.product.v1.ListProductsRequest;
import com.aneesh.grpc.product.v1.Product;
import com.aneesh.grpc.product.v1.ProductServiceGrpc;
import com.aneesh.grpc.product.v1.ProductServiceGrpc.ProductServiceBlockingStub;

/**
 * Uses a real Netty server on a fixed port, not the in-process test transport, because
 * the in-process transport skips the production executor and channel wiring.
 */
@SpringBootTest(properties = "spring.grpc.server.port=19090")
@Import({ProductClientsTestConfig.class, CallProbe.Config.class})
@TestPropertySource(locations = {"classpath:resilience-client.properties"},
        properties = "spring.grpc.client.channel.local.target=static://localhost:19090")
class ResilienceTest {

    @Autowired
    GrpcChannelFactory channels;

    @Autowired
    TestTokens tokens;

    @Autowired
    CallProbe probe;

    private ProductServiceBlockingStub admin;

    @BeforeEach
    void setUp() {
        probe.reset();
        admin = ProductServiceGrpc.newBlockingStub(channels.createChannel("local"))
                .withInterceptors(tokens.admin());
    }

    @Test
    void unavailableIsRetriedUntilTheServerSucceeds() {
        probe.failuresLeft.set(2);

        Product product = admin.getProduct(
                GetProductRequest.newBuilder().setId(1).build());

        assertThat(product.getId()).isEqualTo(1);
        assertThat(probe.attempts.get()).isEqualTo(3);
    }

    @Test
    void retriesStopAtMaxAttempts() {
        probe.failuresLeft.set(100);

        assertThatThrownBy(() -> admin.getProduct(
                GetProductRequest.newBuilder().setId(1).build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, ex ->
                        assertThat(ex.getStatus().getCode()).isEqualTo(Status.Code
                                .UNAVAILABLE));
        assertThat(probe.attempts.get()).isEqualTo(4);
    }

    @Test
    void perMethodTimeoutEndsTheCallWithDeadlineExceeded() {
        probe.delayMillis.set(1000);

        assertThatThrownBy(() -> admin.listProducts(
                ListProductsRequest.getDefaultInstance()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, ex ->
                        assertThat(ex.getStatus().getCode()).isEqualTo(Status.Code
                                .DEADLINE_EXCEEDED));
    }

    @Test
    void clientDeadlineReachesTheServerHandler() {
        // The server sees the client deadline, or the shorter service-config
        // timeout if that is earlier. Either way it is 1 to 5 seconds away.
        admin.withDeadlineAfter(5, TimeUnit.SECONDS)
                .getProduct(GetProductRequest.newBuilder().setId(1).build());

        assertThat(probe.deadline.get()).isNotNull();
        long remaining = probe.deadline.get().timeRemaining(TimeUnit.SECONDS);
        assertThat(remaining).isBetween(1L, 5L);
    }

    @Test
    void gzipCompressedCallSucceeds() {
        Product product = admin.withCompression("gzip")
                .getProduct(GetProductRequest.newBuilder().setId(1).build());

        assertThat(product.getName()).isEqualTo("Mechanical Keyboard");
    }

    @Test
    void grpcHandlersRunOnVirtualThreads() {
        admin.getProduct(GetProductRequest.newBuilder().setId(1).build());

        assertThat(probe.virtualThread.get()).isTrue();
    }
}
