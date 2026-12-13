package com.aneesh.grpc.product.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.aneesh.grpc.product.ProductClientsTestConfig;
import com.aneesh.grpc.product.TestTokens;
import com.aneesh.grpc.product.v1.AddProductsResponse;
import com.aneesh.grpc.product.v1.CreateProductRequest;
import com.aneesh.grpc.product.v1.ListProductsRequest;
import com.aneesh.grpc.product.v1.ListProductsResponse;
import com.aneesh.grpc.product.v1.ListProductReviewsRequest;
import com.aneesh.grpc.product.v1.PriceUpdate;
import com.aneesh.grpc.product.v1.ProductServiceGrpc;
import com.aneesh.grpc.product.v1.Review;
import com.aneesh.grpc.product.v1.WatchPricesRequest;

@SpringBootTest
@AutoConfigureTestGrpcTransport
@Import(ProductClientsTestConfig.class)
class ProductStreamingTest {

    private static final long TIMEOUT_SECONDS = 5;

    @Autowired
    ProductServiceGrpc.ProductServiceBlockingStub blocking;

    @Autowired
    ProductServiceGrpc.ProductServiceStub async;

    @Autowired
    TestTokens tokens;

    ProductServiceGrpc.ProductServiceBlockingStub blockingAdmin;

    ProductServiceGrpc.ProductServiceStub asyncAdmin;

    @BeforeEach
    void authenticateAsAdmin() {
        blockingAdmin = blocking.withInterceptors(tokens.admin());
        asyncAdmin = async.withInterceptors(tokens.admin());
    }

    @Test
    void serverStreamingReturnsReviewsAboveMinimumRating() {
        List<Review> reviews = new ArrayList<>();
        blockingAdmin.listProductReviews(ListProductReviewsRequest.newBuilder()
                        .setProductId(1).setMinRating(4).build())
                .forEachRemaining(reviews::add);

        assertThat(reviews).hasSize(1);
        assertThat(reviews.get(0).getRating()).isEqualTo(5);
        assertThat(reviews.get(0).getComment()).isEqualTo("Solid build");
    }

    @Test
    void clientStreamingAddsAllProductsInOneBatch() throws Exception {
        String category = "bulk-" + UUID.randomUUID();
        CompletableFuture<AddProductsResponse> result = new CompletableFuture<>();
        StreamObserver<CreateProductRequest> requests = asyncAdmin.addProducts(
                observerOf(result));

        requests.onNext(item("Cable A", 500, category));
        requests.onNext(item("Cable B", 700, category));
        requests.onCompleted();

        AddProductsResponse response = result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(response.getAddedCount()).isEqualTo(2);
        assertThat(response.getIdsList()).hasSize(2);
        assertThat(countInCategory(category)).isEqualTo(2);
    }

    @Test
    void clientStreamingWithOneInvalidItemStoresNothing() throws Exception {
        String category = "atomic-" + UUID.randomUUID();
        CompletableFuture<Throwable> failure = new CompletableFuture<>();
        StreamObserver<CreateProductRequest> requests = asyncAdmin.addProducts(
                new StreamObserver<>() {
                    @Override
                    public void onNext(AddProductsResponse value) {
                        failure.complete(null);
                    }

                    @Override
                    public void onError(Throwable t) {
                        failure.complete(t);
                    }

                    @Override
                    public void onCompleted() {
                        failure.complete(null);
                    }
                });

        requests.onNext(item("Good item", 100, category));
        requests.onNext(item("", 100, category));
        requests.onCompleted();

        Throwable error = failure.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(error).isInstanceOf(StatusRuntimeException.class);
        assertThat(((StatusRuntimeException) error).getStatus().getCode())
                .isEqualTo(Status.Code.INVALID_ARGUMENT);
        assertThat(countInCategory(category)).isZero();
    }

    @Test
    void bidiWatchReturnsCurrentPriceForEachRequestedProduct() throws Exception {
        List<PriceUpdate> updates = new ArrayList<>();
        CompletableFuture<Void> done = new CompletableFuture<>();
        StreamObserver<WatchPricesRequest> requests = asyncAdmin.watchPrices(
                new StreamObserver<>() {
                    @Override
                    public void onNext(PriceUpdate update) {
                        updates.add(update);
                    }

                    @Override
                    public void onError(Throwable error) {
                        done.completeExceptionally(error);
                    }

                    @Override
                    public void onCompleted() {
                        done.complete(null);
                    }
                });

        requests.onNext(WatchPricesRequest.newBuilder().addProductIds(1)
                .addProductIds(2).build());
        requests.onCompleted();
        done.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertThat(updates).extracting(PriceUpdate::getProductId).containsExactly(1L, 2L);
        assertThat(updates.get(0).getPriceCents()).isEqualTo(12900);
        assertThat(updates.get(0).hasObservedAt()).isTrue();
    }

    @Test
    void bidiWatchWithUnknownProductEndsWithNotFound() throws Exception {
        CompletableFuture<Throwable> error = new CompletableFuture<>();
        StreamObserver<WatchPricesRequest> requests = asyncAdmin.watchPrices(
                new StreamObserver<>() {
                    @Override
                    public void onNext(PriceUpdate update) {
                    }

                    @Override
                    public void onError(Throwable t) {
                        error.complete(t);
                    }

                    @Override
                    public void onCompleted() {
                        error.complete(null);
                    }
                });

        requests.onNext(WatchPricesRequest.newBuilder().addProductIds(987654).build());

        Throwable failure = error.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(failure).isInstanceOf(StatusRuntimeException.class);
        assertThat(((StatusRuntimeException) failure).getStatus().getCode())
                .isEqualTo(Status.Code.NOT_FOUND);
    }

    private static CreateProductRequest item(String name, long price, String category) {
        return CreateProductRequest.newBuilder()
                .setName(name).setPriceCents(price).setCategory(category).build();
    }

    private static StreamObserver<AddProductsResponse> observerOf(
            CompletableFuture<AddProductsResponse> result) {
        return new StreamObserver<>() {
            @Override
            public void onNext(AddProductsResponse value) {
                result.complete(value);
            }

            @Override
            public void onError(Throwable t) {
                result.complete(null);
            }

            @Override
            public void onCompleted() {
                result.complete(null);
            }
        };
    }

    private int countInCategory(String category) {
        return (int) blockingAdmin.listProducts(ListProductsRequest.newBuilder()
                .setCategory(category).setSize(100).build()).getTotal();
    }
}
