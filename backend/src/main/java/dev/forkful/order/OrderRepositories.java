package dev.forkful.order;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

final class OrderRepositories {
    private OrderRepositories() {}
}

interface OrderRepository extends JpaRepository<Order, UUID> {
    Optional<Order> findByCustomerIdAndIdempotencyKey(UUID customerId, String idempotencyKey);

    @EntityGraph(attributePaths = "items")
    Page<Order> findByCustomerIdOrderByCreatedAtDesc(UUID customerId, Pageable pageable);

    @EntityGraph(attributePaths = "items")
    List<Order> findByRestaurantIdInAndStatusInOrderByCreatedAtAsc(Collection<UUID> restaurantIds,
            Collection<OrderStatus> statuses);

    @EntityGraph(attributePaths = "items")
    List<Order> findTop50ByRestaurantIdInAndStatusInOrderByUpdatedAtDesc(Collection<UUID> restaurantIds,
            Collection<OrderStatus> statuses);
}

interface OrderStatusChangeRepository extends JpaRepository<OrderStatusChange, Long> {
    List<OrderStatusChange> findByOrderIdOrderById(UUID orderId);
}
