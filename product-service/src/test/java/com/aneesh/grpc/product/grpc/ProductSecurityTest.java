package com.aneesh.grpc.product.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.aneesh.grpc.product.ProductClientsTestConfig;
import com.aneesh.grpc.product.TestTokens;
import com.aneesh.grpc.product.v1.CreateProductRequest;
import com.aneesh.grpc.product.v1.DeleteProductRequest;
import com.aneesh.grpc.product.v1.GetProductRequest;
import com.aneesh.grpc.product.v1.Product;
import com.aneesh.grpc.product.v1.ProductServiceGrpc.ProductServiceBlockingStub;

@SpringBootTest
@AutoConfigureTestGrpcTransport
@Import(ProductClientsTestConfig.class)
class ProductSecurityTest {

    @Autowired
    ProductServiceBlockingStub stub;

    @Autowired
    TestTokens tokens;

    @Test
    void anonymousCallIsUnauthenticated() {
        assertCode(() -> stub.getProduct(GetProductRequest.newBuilder().setId(1).build()),
                Status.Code.UNAUTHENTICATED);
    }

    @Test
    void expiredTokenIsRejected() {
        ProductServiceBlockingStub expired = stub.withInterceptors(tokens.expired());

        assertCode(() -> expired.getProduct(GetProductRequest.newBuilder().setId(1)
                .build()),
                Status.Code.UNAUTHENTICATED);
    }

    @Test
    void readerCanReadButNotDelete() {
        ProductServiceBlockingStub reader = stub.withInterceptors(tokens.reader());

        Product product = reader.getProduct(GetProductRequest.newBuilder().setId(1)
                .build());
        assertThat(product.getId()).isEqualTo(1);

        assertCode(() -> reader.deleteProduct(DeleteProductRequest.newBuilder()
                        .setId(product.getId()).build()),
                Status.Code.PERMISSION_DENIED);
    }

    @Test
    void adminCanDelete() {
        ProductServiceBlockingStub admin = stub.withInterceptors(tokens.admin());
        long id = admin.createProduct(CreateProductRequest.newBuilder()
                .setName("Temporary").setPriceCents(1).setCategory("temp").build())
                        .getId();

        admin.deleteProduct(DeleteProductRequest.newBuilder().setId(id).build());

        assertCode(() -> admin.getProduct(GetProductRequest.newBuilder().setId(id)
                .build()),
                Status.Code.NOT_FOUND);
    }

    private static void assertCode(Runnable call, Status.Code expected) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(StatusRuntimeException.class, ex ->
                        assertThat(ex.getStatus().getCode()).isEqualTo(expected));
    }
}
