package com.aneesh.grpc.client;

import com.google.protobuf.Any;
import com.google.protobuf.Empty;
import com.google.rpc.BadRequest;
import io.grpc.Status;
import io.grpc.protobuf.StatusProto;
import io.grpc.stub.StreamObserver;
import org.springframework.grpc.server.service.GrpcService;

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

/** In-memory stand-in for product-service, so the client can be tested alone. */
@GrpcService
class FakeProductService extends ProductServiceGrpc.ProductServiceImplBase {

    @Override
    public void getProduct(GetProductRequest request, StreamObserver<Product> observer) {
        if (request.getId() == 999999) {
            observer.onError(Status.NOT_FOUND.withDescription("Product 999999 not found")
                    .asRuntimeException());
            return;
        }
        observer.onNext(product(request.getId(), "Fake " + request.getId()));
        observer.onCompleted();
    }

    @Override
    public void listProducts(ListProductsRequest request,
                             StreamObserver<ListProductsResponse> observer) {
        observer.onNext(ListProductsResponse.newBuilder().setTotal(2).build());
        observer.onCompleted();
    }

    @Override
    public void createProduct(CreateProductRequest request,
            StreamObserver<Product> observer) {
        if (request.getName().isEmpty()) {
            BadRequest badRequest = BadRequest.newBuilder()
                    .addFieldViolations(BadRequest.FieldViolation.newBuilder()
                            .setField("name").setDescription("must not be blank"))
                    .build();
            observer.onError(StatusProto.toStatusException(com.google.rpc.Status
                    .newBuilder()
                    .setCode(Status.Code.INVALID_ARGUMENT.value())
                    .setMessage("Request validation failed")
                    .addDetails(Any.pack(badRequest))
                    .build()));
            return;
        }
        observer.onNext(product(42, request.getName()));
        observer.onCompleted();
    }

    @Override
    public void updateProduct(UpdateProductRequest request,
            StreamObserver<Product> observer) {
        observer.onNext(product(request.getId(), request.getName()));
        observer.onCompleted();
    }

    @Override
    public void deleteProduct(DeleteProductRequest request,
            StreamObserver<Empty> observer) {
        observer.onNext(Empty.getDefaultInstance());
        observer.onCompleted();
    }

    @Override
    public void listProductReviews(ListProductReviewsRequest request,
                                   StreamObserver<Review> observer) {
        observer.onNext(Review.newBuilder().setId(1).setRating(5).setComment("a")
                .build());
        observer.onNext(Review.newBuilder().setId(2).setRating(3).setComment("b")
                .build());
        observer.onCompleted();
    }

    @Override
    public StreamObserver<CreateProductRequest> addProducts(
            StreamObserver<AddProductsResponse> observer) {
        return new StreamObserver<>() {
            private int count;

            @Override
            public void onNext(CreateProductRequest value) {
                count++;
            }

            @Override
            public void onError(Throwable t) {
            }

            @Override
            public void onCompleted() {
                observer.onNext(AddProductsResponse.newBuilder().setAddedCount(count)
                        .build());
                observer.onCompleted();
            }
        };
    }

    @Override
    public StreamObserver<WatchPricesRequest> watchPrices(
            StreamObserver<PriceUpdate> observer) {
        return new StreamObserver<>() {
            @Override
            public void onNext(WatchPricesRequest value) {
                for (long id : value.getProductIdsList()) {
                    observer.onNext(PriceUpdate.newBuilder()
                            .setProductId(id).setPriceCents(100).build());
                }
            }

            @Override
            public void onError(Throwable t) {
            }

            @Override
            public void onCompleted() {
                observer.onCompleted();
            }
        };
    }

    private static Product product(long id, String name) {
        return Product.newBuilder().setId(id).setName(name).setPriceCents(100)
                .setCategory("fake").build();
    }
}
