package com.aneesh.grpc.product.grpc;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.google.protobuf.Empty;

import io.grpc.stub.StreamObserver;
import org.springframework.data.domain.Page;
import org.springframework.grpc.server.service.GrpcService;

import com.aneesh.grpc.product.persistence.ProductEntity;
import com.aneesh.grpc.product.service.ProductCommand;
import com.aneesh.grpc.product.service.ProductService;
import com.aneesh.grpc.product.v1.AddProductsResponse;
import com.aneesh.grpc.product.v1.CreateProductRequest;
import com.aneesh.grpc.product.v1.DeleteProductRequest;
import com.aneesh.grpc.product.v1.GetProductRequest;
import com.aneesh.grpc.product.v1.ListProductReviewsRequest;
import com.aneesh.grpc.product.v1.ListProductsRequest;
import com.aneesh.grpc.product.v1.ListProductsResponse;
import com.aneesh.grpc.product.v1.PriceUpdate;
import com.aneesh.grpc.product.v1.Review;
import com.aneesh.grpc.product.v1.Product;
import com.aneesh.grpc.product.v1.ProductServiceGrpc;
import com.aneesh.grpc.product.v1.UpdateProductRequest;
import com.aneesh.grpc.product.v1.WatchPricesRequest;

/** Thin gRPC adapter: decode the request, call the service, encode the reply. */
@GrpcService
public class ProductGrpcService extends ProductServiceGrpc.ProductServiceImplBase {

    private final ProductService service;

    public ProductGrpcService(ProductService service) {
        this.service = service;
    }

    @Override
    public void getProduct(GetProductRequest request, StreamObserver<Product> observer) {
        reply(observer, ProductMapper.toProto(service.get(request.getId())));
    }

    @Override
    public void listProducts(ListProductsRequest request,
                             StreamObserver<ListProductsResponse> observer) {
        Page<ProductEntity> page =
                service.list(request.getCategory(), request.getPage(), request.getSize());
        ListProductsResponse.Builder response = ListProductsResponse.newBuilder()
                .setTotal(page.getTotalElements());
        page.forEach(product -> response.addProducts(ProductMapper.toProto(product)));
        reply(observer, response.build());
    }

    @Override
    public void createProduct(CreateProductRequest request,
            StreamObserver<Product> observer) {
        ProductEntity created = service.create(ProductMapper.toCommand(request));
        reply(observer, ProductMapper.toProto(created));
    }

    @Override
    public void updateProduct(UpdateProductRequest request,
            StreamObserver<Product> observer) {
        ProductEntity updated =
                service.update(request.getId(), ProductMapper.toCommand(request));
        reply(observer, ProductMapper.toProto(updated));
    }

    @Override
    public void deleteProduct(DeleteProductRequest request,
            StreamObserver<Empty> observer) {
        service.delete(request.getId());
        reply(observer, Empty.getDefaultInstance());
    }

    @Override
    public void listProductReviews(ListProductReviewsRequest request,
                                   StreamObserver<Review> observer) {
        service.reviews(request.getProductId(), request.getMinRating())
                .forEach(review -> observer.onNext(ProductMapper.toProto(review)));
        observer.onCompleted();
    }

    /**
     * Client streaming. Requests are buffered and written in one transaction when the
     * client finishes, so a validation error on any item stores nothing.
     */
    @Override
    public StreamObserver<CreateProductRequest> addProducts(
            StreamObserver<AddProductsResponse> observer) {
        List<ProductCommand> batch = new ArrayList<>();
        return new StreamObserver<>() {
            @Override
            public void onNext(CreateProductRequest request) {
                batch.add(ProductMapper.toCommand(request));
            }

            @Override
            public void onError(Throwable error) {
                // The client cancelled; nothing has been written yet.
            }

            @Override
            public void onCompleted() {
                List<Long> ids = service.createAll(batch);
                reply(observer, AddProductsResponse.newBuilder()
                        .setAddedCount(ids.size())
                        .addAllIds(ids)
                        .build());
            }
        };
    }

    /**
     * Bidirectional streaming. Each request names product IDs; the server answers with
     * the current price of each. An unknown ID ends the stream with NOT_FOUND.
     */
    @Override
    public StreamObserver<WatchPricesRequest> watchPrices(
            StreamObserver<PriceUpdate> observer) {
        return new StreamObserver<>() {
            @Override
            public void onNext(WatchPricesRequest request) {
                for (long id : request.getProductIdsList()) {
                    ProductEntity product = service.get(id);
                    observer.onNext(PriceUpdate.newBuilder()
                            .setProductId(product.getId())
                            .setPriceCents(product.getPriceCents())
                            .setObservedAt(ProductMapper.toTimestamp(Instant.now()))
                            .build());
                }
            }

            @Override
            public void onError(Throwable error) {
                // The client cancelled the watch.
            }

            @Override
            public void onCompleted() {
                observer.onCompleted();
            }
        };
    }

    private static <T> void reply(StreamObserver<T> observer, T message) {
        observer.onNext(message);
        observer.onCompleted();
    }
}
