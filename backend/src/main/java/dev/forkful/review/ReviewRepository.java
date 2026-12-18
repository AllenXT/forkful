package dev.forkful.review;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewRepository extends JpaRepository<Review, UUID> {
    boolean existsByOrderId(UUID orderId);

    Page<Review> findByRestaurantIdOrderByCreatedAtDesc(UUID restaurantId, Pageable pageable);
}
