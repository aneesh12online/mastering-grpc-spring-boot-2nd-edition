package com.aneesh.grpc.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import com.google.protobuf.Any;
import com.google.protobuf.InvalidProtocolBufferException;
import com.google.rpc.BadRequest;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import io.grpc.stub.StreamObserver;
import org.springframework.stereotype.Component;

import com.aneesh.grpc.product.v1.AddProductsResponse;
import com.aneesh.grpc.product.v1.CreateProductRequest;
import com.aneesh.grpc.product.v1.DeleteProductRequest;
import com.aneesh.grpc.product.v1.GetProductRequest;
import com.aneesh.grpc.product.v1.ListProductReviewsRequest;
import com.aneesh.grpc.product.v1.ListProductsRequest;
import com.aneesh.grpc.product.v1.ListProductsResponse;
import com.aneesh.grpc.product.v1.PriceUpdate;
import com.aneesh.grpc.product.v1.Product;
import com.aneesh.grpc.product.v1.ProductServiceGrpc;
import com.aneesh.grpc.product.v1.Review;
import com.aneesh.grpc.product.v1.UpdateProductRequest;
import com.aneesh.grpc.product.v1.WatchPricesRequest;

/**
 * Calls every RPC through the blocking, async and future stubs, with deadlines.
 * Returns one line per step so the caller can print or assert on them.
 */
@Component
public class ProductDemo {

    private static final long TIMEOUT_SECONDS = 5;

    private final ProductServiceGrpc.ProductServiceBlockingStub blocking;
    private final ProductServiceGrpc.ProductServiceStub async;
    private final ProductServiceGrpc.ProductServiceFutureStub future;

    public ProductDemo(ProductServiceGrpc.ProductServiceBlockingStub blocking,
                       ProductServiceGrpc.ProductServiceStub async,
                       ProductServiceGrpc.ProductServiceFutureStub future) {
        this.blocking = blocking;
        this.async = async;
        this.future = future;
    }

    public List<String> run() {
        List<String> lines = new ArrayList<>();
        blockingCalls(lines);
        asyncCalls(lines);
        futureCalls(lines);
        streamingCalls(lines);
        compressedAndDeadlineCalls(lines);
        deadlinesAndErrors(lines);
        return lines;
    }

    /** gzip on one call, and a deadline the server can read from its Context. */
    private void compressedAndDeadlineCalls(List<String> lines) {
        Product gzipped = blocking.withCompression("gzip")
                .getProduct(GetProductRequest.newBuilder().setId(1).build());
        lines.add("gzip getProduct: " + gzipped.getName());

        // The server sees this deadline. The service-config timeout applies as well.
        Product bounded = blocking.withDeadlineAfter(3, TimeUnit.SECONDS)
                .getProduct(GetProductRequest.newBuilder().setId(2).build());
        lines.add("bounded getProduct: " + bounded.getName());
    }

    private void blockingCalls(List<String> lines) {
        Product keyboard = blocking.getProduct(GetProductRequest.newBuilder().setId(1)
                .build());
        lines.add("blocking getProduct: " + keyboard.getName());

        ListProductsResponse page = blocking.listProducts(ListProductsRequest.newBuilder()
                .setCategory("peripherals").setPage(0).setSize(10).build());
        lines.add("blocking listProducts: " + page.getTotal() + " in peripherals");

        Product mug = blocking.createProduct(CreateProductRequest.newBuilder()
                .setName("Demo Mug").setDescription("Ceramic").setPriceCents(1500)
                .setCategory("demo").build());
        lines.add("blocking createProduct: id " + mug.getId());

        Product renamed = blocking.updateProduct(UpdateProductRequest.newBuilder()
                .setId(mug.getId()).setName("Demo Mug XL").setDescription("Ceramic")
                .setPriceCents(1800).setCategory("demo").build());
        lines.add("blocking updateProduct: " + renamed.getName());

        blocking.deleteProduct(DeleteProductRequest.newBuilder().setId(mug.getId())
                .build());
        lines.add("blocking deleteProduct: id " + mug.getId() + " removed");
    }

    private void asyncCalls(List<String> lines) {
        CompletableFuture<Product> result = new CompletableFuture<>();
        async.getProduct(GetProductRequest.newBuilder().setId(2).build(),
                new StreamObserver<>() {
                    @Override
                    public void onNext(Product value) {
                        result.complete(value);
                    }

                    @Override
                    public void onError(Throwable t) {
                        result.completeExceptionally(t);
                    }

                    @Override
                    public void onCompleted() {
                        // Unary: onNext has already completed the future.
                    }
                });
        attempt(lines, "async getProduct", () -> result.get(TIMEOUT_SECONDS, TimeUnit
                .SECONDS)
                .getName());
    }

    private void futureCalls(List<String> lines) {
        attempt(lines, "future getProduct", () -> future
                .getProduct(GetProductRequest.newBuilder().setId(3).build())
                .get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .getName());
    }

    private void streamingCalls(List<String> lines) {
        // Server streaming: the server sends one message per review.
        List<Review> reviews = new ArrayList<>();
        blocking.listProductReviews(ListProductReviewsRequest.newBuilder()
                        .setProductId(1).setMinRating(0).build())
                .forEachRemaining(reviews::add);
        double average = reviews.stream().mapToInt(Review::getRating).average().orElse(0);
        lines.add("server stream listProductReviews: " + reviews.size()
                + " reviews, average rating " + String.format("%.1f", average));

        // Client streaming: send a batch, then wait for one summary.
        CompletableFuture<AddProductsResponse> summary = new CompletableFuture<>();
        StreamObserver<CreateProductRequest> upload = async.addProducts(
                new StreamObserver<>() {
                    @Override
                    public void onNext(AddProductsResponse value) {
                        summary.complete(value);
                    }

                    @Override
                    public void onError(Throwable t) {
                        summary.completeExceptionally(t);
                    }

                    @Override
                    public void onCompleted() {
                        // The server replies once, in onNext.
                    }
                });
        for (int i = 1; i <= 3; i++) {
            upload.onNext(CreateProductRequest.newBuilder()
                    .setName("Batch item " + i).setPriceCents(100L * i)
                    .setCategory("batch").build());
        }
        upload.onCompleted();
        attempt(lines, "client stream addProducts", () -> "added "
                + summary.get(TIMEOUT_SECONDS, TimeUnit.SECONDS).getAddedCount());

        // Bidirectional: ask for two prices, then one more, and collect the updates.
        List<PriceUpdate> updates = new ArrayList<>();
        CompletableFuture<Void> finished = new CompletableFuture<>();
        StreamObserver<WatchPricesRequest> watch = async
                .watchPrices(new StreamObserver<>() {
            @Override
            public void onNext(PriceUpdate value) {
                updates.add(value);
            }

            @Override
            public void onError(Throwable t) {
                finished.completeExceptionally(t);
            }

            @Override
            public void onCompleted() {
                finished.complete(null);
            }
        });
        watch.onNext(WatchPricesRequest.newBuilder().addProductIds(1).addProductIds(2)
                .build());
        watch.onNext(WatchPricesRequest.newBuilder().addProductIds(3).build());
        watch.onCompleted();
        attempt(lines, "bidi watchPrices", () -> {
            finished.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return updates.size() + " price updates";
        });
    }

    private void deadlinesAndErrors(List<String> lines) {
        // A 1 ns deadline cannot be met, so the client gives up before the reply.
        attempt(lines, "deadline getProduct", () -> blocking
                .withDeadlineAfter(1, TimeUnit.NANOSECONDS)
                .getProduct(GetProductRequest.newBuilder().setId(1).build())
                .getName());

        attempt(lines, "error getProduct(999999)", () -> blocking
                .getProduct(GetProductRequest.newBuilder().setId(999999).build())
                .getName());

        try {
            blocking.createProduct(CreateProductRequest.newBuilder()
                    .setName("").setPriceCents(1).setCategory("x").build());
            lines.add("error createProduct: unexpectedly succeeded");
        } catch (StatusRuntimeException e) {
            lines.add("error createProduct: " + e.getStatus().getCode()
                    + " fields " + invalidFields(e));
        }
    }

    /** Reads the google.rpc.BadRequest detail that the server attaches. */
    static List<String> invalidFields(StatusRuntimeException e) {
        List<String> fields = new ArrayList<>();
        com.google.rpc.Status rich = StatusProto.fromThrowable(e);
        if (rich == null) {
            return fields;
        }
        for (Any detail : rich.getDetailsList()) {
            if (detail.is(BadRequest.class)) {
                try {
                    detail.unpack(BadRequest.class).getFieldViolationsList()
                            .forEach(v -> fields.add(v.getField()));
                } catch (InvalidProtocolBufferException ex) {
                    throw new IllegalStateException(ex);
                }
            }
        }
        return fields;
    }

    private static void attempt(List<String> lines, String label, Step step) {
        try {
            lines.add(label + ": " + step.run());
        } catch (Exception e) {
            lines.add(label + ": failed with " + describe(e));
        }
    }

    private static String describe(Throwable t) {
        Throwable cause = t instanceof ExecutionException && t.getCause() != null
                ? t.getCause() : t;
        if (cause instanceof StatusRuntimeException sre) {
            return sre.getStatus().getCode().name();
        }
        return cause.getClass().getSimpleName();
    }

    @FunctionalInterface
    private interface Step {
        String run() throws Exception;
    }
}
