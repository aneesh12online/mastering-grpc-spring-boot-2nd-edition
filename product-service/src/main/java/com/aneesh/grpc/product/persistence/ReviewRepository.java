package com.aneesh.grpc.product.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewRepository extends JpaRepository<ReviewEntity, Long> {

    List<ReviewEntity> findByProductIdAndRatingGreaterThanEqualOrderByIdAsc(
            Long productId, int minRating);

    void deleteByProductId(Long productId);
}
