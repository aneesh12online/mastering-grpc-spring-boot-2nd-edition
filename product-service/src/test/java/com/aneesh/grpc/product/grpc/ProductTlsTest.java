package com.aneesh.grpc.product.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import io.grpc.ManagedChannel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.test.context.ActiveProfiles;

import com.aneesh.grpc.product.ProductClientsTestConfig;
import com.aneesh.grpc.product.TestTokens;
import com.aneesh.grpc.product.v1.GetProductRequest;
import com.aneesh.grpc.product.v1.Product;
import com.aneesh.grpc.product.v1.ProductServiceGrpc;

/** Real network test over TLS: no in-process transport, so the bundle is exercised. */
@SpringBootTest
@ActiveProfiles("tls")
@Import(ProductClientsTestConfig.class)
class ProductTlsTest {

    @Autowired
    GrpcChannelFactory channels;

    @Autowired
    TestTokens tokens;

    private ManagedChannel channel;

    @AfterEach
    void closeChannel() {
        if (channel != null) {
            channel.shutdownNow();
        }
    }

    @Test
    void getProductOverTls() {
        channel = channels.createChannel("secure");
        ProductServiceGrpc.ProductServiceBlockingStub stub =
                ProductServiceGrpc.newBlockingStub(channel)
                        .withInterceptors(tokens.admin());

        Product product = stub.getProduct(GetProductRequest.newBuilder().setId(2)
                .build());

        assertThat(product.getName()).isEqualTo("USB-C Hub");
    }
}
