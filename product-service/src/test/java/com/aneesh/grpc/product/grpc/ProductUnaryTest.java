package com.aneesh.grpc.product.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import com.google.protobuf.Any;
import com.google.protobuf.Empty;
import com.google.rpc.BadRequest;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import org.junit.jupiter.api.BeforeEach;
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
import com.aneesh.grpc.product.v1.ListProductsRequest;
import com.aneesh.grpc.product.v1.ListProductsResponse;
import com.aneesh.grpc.product.v1.Product;
import com.aneesh.grpc.product.v1.ProductServiceGrpc.ProductServiceBlockingStub;
import com.aneesh.grpc.product.v1.UpdateProductRequest;

@SpringBootTest
@AutoConfigureTestGrpcTransport
@Import(ProductClientsTestConfig.class)
class ProductUnaryTest {

    @Autowired
    ProductServiceBlockingStub stub;

    @Autowired
    TestTokens tokens;

    ProductServiceBlockingStub admin;

    @BeforeEach
    void authenticateAsAdmin() {
        admin = stub.withInterceptors(tokens.admin());
    }

    @Test
    void getProductReturnsSeededProduct() {
        Product product = admin.getProduct(GetProductRequest.newBuilder().setId(1)
                .build());

        assertThat(product.getName()).isEqualTo("Mechanical Keyboard");
        assertThat(product.getPriceCents()).isEqualTo(12900);
        assertThat(product.hasCreatedAt()).isTrue();
    }

    @Test
    void getUnknownProductIsNotFound() {
        assertThatThrownBy(() -> admin.getProduct(GetProductRequest.newBuilder()
                .setId(999999).build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, ex ->
                        assertThat(ex.getStatus().getCode()).isEqualTo(Status.Code
                                .NOT_FOUND));
    }

    @Test
    void createThenUpdateThenDelete() {
        String category = "unary-" + UUID.randomUUID();
        Product created = admin.createProduct(CreateProductRequest.newBuilder()
                .setName("Desk Lamp").setDescription("LED").setPriceCents(3999)
                .setCategory(category).build());
        assertThat(created.getId()).isPositive();

        Product updated = admin.updateProduct(UpdateProductRequest.newBuilder()
                .setId(created.getId()).setName("Desk Lamp Pro")
                        .setDescription("LED, dimmable")
                .setPriceCents(4999).setCategory(category).build());
        assertThat(updated.getName()).isEqualTo("Desk Lamp Pro");
        assertThat(updated.getPriceCents()).isEqualTo(4999);

        Empty ignored = admin.deleteProduct(DeleteProductRequest.newBuilder()
                .setId(created.getId()).build());
        assertThat(ignored).isEqualTo(Empty.getDefaultInstance());
        assertThatThrownBy(() -> admin.getProduct(GetProductRequest.newBuilder()
                .setId(created.getId()).build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, ex ->
                        assertThat(ex.getStatus().getCode()).isEqualTo(Status.Code
                                .NOT_FOUND));
    }

    @Test
    void listFiltersByCategoryAndPages() {
        String category = "list-" + UUID.randomUUID();
        for (int i = 0; i < 3; i++) {
            admin.createProduct(CreateProductRequest.newBuilder()
                    .setName("Item " + i).setPriceCents(100L * i).setCategory(category)
                            .build());
        }

        ListProductsResponse firstPage = admin.listProducts(ListProductsRequest
                .newBuilder()
                .setCategory(category).setPage(0).setSize(2).build());
        ListProductsResponse secondPage = admin.listProducts(ListProductsRequest
                .newBuilder()
                .setCategory(category).setPage(1).setSize(2).build());

        assertThat(firstPage.getTotal()).isEqualTo(3);
        assertThat(firstPage.getProductsList()).hasSize(2);
        assertThat(secondPage.getProductsList()).hasSize(1);
        assertThat(firstPage.getProductsList())
                .allSatisfy(product -> assertThat(product.getCategory())
                        .isEqualTo(category));
    }

    @Test
    void createWithBlankNameIsInvalidArgumentWithFieldDetails() {
        assertThatThrownBy(() -> admin.createProduct(CreateProductRequest.newBuilder()
                .setName(" ").setPriceCents(10).setCategory("x").build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, ex -> {
                    assertThat(ex.getStatus().getCode()).isEqualTo(Status.Code
                            .INVALID_ARGUMENT);
                    com.google.rpc.Status rich = StatusProto.fromThrowable(ex);
                    assertThat(rich).isNotNull();
                    Any detail = rich.getDetails(0);
                    BadRequest badRequest = unpack(detail);
                    assertThat(badRequest.getFieldViolationsList())
                            .anySatisfy(v -> assertThat(v.getField()).isEqualTo("name"));
                });
    }

    @Test
    void negativePriceIsInvalidArgument() {
        assertThatThrownBy(() -> admin.createProduct(CreateProductRequest.newBuilder()
                .setName("Cable").setPriceCents(-1).setCategory("cables").build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, ex ->
                        assertThat(ex.getStatus().getCode()).isEqualTo(Status.Code
                                .INVALID_ARGUMENT));
    }

    @Test
    void oversizedPageIsInvalidArgument() {
        assertThatThrownBy(() -> admin.listProducts(ListProductsRequest.newBuilder()
                .setSize(500).build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, ex ->
                        assertThat(ex.getStatus().getCode()).isEqualTo(Status.Code
                                .INVALID_ARGUMENT));
    }

    private static BadRequest unpack(Any detail) {
        try {
            return detail.unpack(BadRequest.class);
        } catch (com.google.protobuf.InvalidProtocolBufferException e) {
            throw new IllegalStateException(e);
        }
    }
}
