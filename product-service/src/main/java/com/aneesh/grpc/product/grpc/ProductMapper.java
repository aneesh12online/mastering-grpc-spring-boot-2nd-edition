package com.aneesh.grpc.product.grpc;

import java.time.Instant;

import com.google.protobuf.Timestamp;

import com.aneesh.grpc.product.persistence.ProductEntity;
import com.aneesh.grpc.product.persistence.ReviewEntity;
import com.aneesh.grpc.product.service.ProductCommand;
import com.aneesh.grpc.product.v1.CreateProductRequest;
import com.aneesh.grpc.product.v1.Product;
import com.aneesh.grpc.product.v1.Review;
import com.aneesh.grpc.product.v1.UpdateProductRequest;

final class ProductMapper {

    private ProductMapper() {
    }

    static Product toProto(ProductEntity entity) {
        return Product.newBuilder()
                .setId(entity.getId())
                .setName(entity.getName())
                .setDescription(entity.getDescription())
                .setPriceCents(entity.getPriceCents())
                .setCategory(entity.getCategory())
                .setCreatedAt(toTimestamp(entity.getCreatedAt()))
                .build();
    }

    static Review toProto(ReviewEntity entity) {
        return Review.newBuilder()
                .setId(entity.getId())
                .setProductId(entity.getProductId())
                .setRating(entity.getRating())
                .setComment(entity.getComment())
                .build();
    }

    static ProductCommand toCommand(CreateProductRequest request) {
        return new ProductCommand(request.getName(), request.getDescription(),
                request.getPriceCents(), request.getCategory());
    }

    static ProductCommand toCommand(UpdateProductRequest request) {
        return new ProductCommand(request.getName(), request.getDescription(),
                request.getPriceCents(), request.getCategory());
    }

    static Timestamp toTimestamp(Instant instant) {
        return Timestamp.newBuilder()
                .setSeconds(instant.getEpochSecond())
                .setNanos(instant.getNano())
                .build();
    }
}
