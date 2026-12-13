package com.aneesh.grpc.product.service;

import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.aneesh.grpc.product.persistence.ProductEntity;
import com.aneesh.grpc.product.persistence.ProductRepository;
import com.aneesh.grpc.product.persistence.ReviewEntity;
import com.aneesh.grpc.product.persistence.ReviewRepository;

@Service
@Transactional
@Validated
public class ProductService {

    private final ProductRepository products;
    private final ReviewRepository reviews;

    public ProductService(ProductRepository products, ReviewRepository reviews) {
        this.products = products;
        this.reviews = reviews;
    }

    @Transactional(readOnly = true)
    public ProductEntity get(@Positive long id) {
        return products.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public Page<ProductEntity> list(
            String category, @PositiveOrZero int page, @Min(1) @Max(100) int size) {
        PageRequest request = PageRequest.of(page, size, Sort.by("id"));
        return category.isBlank()
                ? products.findAll(request)
                : products.findByCategory(category, request);
    }

    public ProductEntity create(@Valid ProductCommand command) {
        return products.save(ProductEntity.from(command, Instant.now()));
    }

    /** All or nothing: one transaction, so a bad item leaves the table unchanged. */
    public List<Long> createAll(List<@Valid ProductCommand> commands) {
        return commands.stream()
                .map(this::create)
                .map(ProductEntity::getId)
                .toList();
    }

    public ProductEntity update(@Positive long id, @Valid ProductCommand command) {
        ProductEntity product = get(id);
        product.apply(command);
        return product;
    }

    public void delete(@Positive long id) {
        ProductEntity product = get(id);
        reviews.deleteByProductId(id);
        products.delete(product);
    }

    @Transactional(readOnly = true)
    public List<ReviewEntity> reviews(@Positive long productId,
            @PositiveOrZero int minRating) {
        get(productId);
        return reviews.findByProductIdAndRatingGreaterThanEqualOrderByIdAsc(
                productId, minRating);
    }
}
