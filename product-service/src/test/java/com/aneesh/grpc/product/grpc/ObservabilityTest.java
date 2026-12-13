package com.aneesh.grpc.product.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.api.trace.SpanKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.aneesh.grpc.product.ProductClientsTestConfig;
import com.aneesh.grpc.product.TestTokens;
import com.aneesh.grpc.product.v1.GetProductRequest;
import com.aneesh.grpc.product.v1.ProductServiceGrpc.ProductServiceBlockingStub;

@SpringBootTest
@AutoConfigureTestGrpcTransport
@Import({ProductClientsTestConfig.class, CallProbe.Config.class,
    ObservabilityTest.SpanConfig.class})
class ObservabilityTest {

    @Autowired
    ProductServiceBlockingStub stub;

    @Autowired
    TestTokens tokens;

    @Autowired
    CallProbe probe;

    @Autowired
    InMemorySpanExporter spans;

    @BeforeEach
    void setUp() {
        probe.reset();
        spans.reset();
    }

    @Test
    void grpcCallIsTracedAndItsTraceIdReachesTheMdc() throws InterruptedException {
        stub.withInterceptors(tokens.admin())
                .getProduct(GetProductRequest.newBuilder().setId(1).build());

        SpanData serverSpan = awaitSpan(SpanKind.SERVER);

        assertThat(serverSpan.getTraceId()).hasSize(32);
        assertThat(probe.traceId.get()).isEqualTo(serverSpan.getTraceId());
    }

    private SpanData awaitSpan(SpanKind kind) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (System.nanoTime() < deadline) {
            List<SpanData> matches = spans.getFinishedSpanItems().stream()
                    .filter(span -> span.getKind() == kind).toList();
            if (!matches.isEmpty()) {
                return matches.get(0);
            }
            Thread.sleep(50);
        }
        throw new AssertionError("no finished " + kind + " span within 5 seconds");
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SpanConfig {

        @Bean
        InMemorySpanExporter spanExporter() {
            return InMemorySpanExporter.create();
        }
    }
}
