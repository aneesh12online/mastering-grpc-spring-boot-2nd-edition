package com.aneesh.grpc.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@AutoConfigureTestGrpcTransport
class ProductDemoTest {

    @Autowired
    ProductDemo demo;

    @Test
    void demoCallsEveryRpcTypeThroughEveryStubKind() {
        assertThat(demo.run()).containsExactly(
                "blocking getProduct: Fake 1",
                "blocking listProducts: 2 in peripherals",
                "blocking createProduct: id 42",
                "blocking updateProduct: Demo Mug XL",
                "blocking deleteProduct: id 42 removed",
                "async getProduct: Fake 2",
                "future getProduct: Fake 3",
                "server stream listProductReviews: 2 reviews, average rating 4.0",
                "client stream addProducts: added 3",
                "bidi watchPrices: 3 price updates",
                "gzip getProduct: Fake 1",
                "bounded getProduct: Fake 2",
                "deadline getProduct: failed with DEADLINE_EXCEEDED",
                "error getProduct(999999): failed with NOT_FOUND",
                "error createProduct: INVALID_ARGUMENT fields [name]");
    }
}
