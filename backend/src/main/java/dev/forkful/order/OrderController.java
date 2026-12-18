package dev.forkful.order;

import dev.forkful.auth.CurrentUser;
import dev.forkful.common.PageResponse;
import dev.forkful.order.OrderDtos.CheckoutRequest;
import dev.forkful.order.OrderDtos.OrderView;
import dev.forkful.order.OrderDtos.TransitionRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderController {
    private final CheckoutService checkout;
    private final OrderService orders;

    public OrderController(CheckoutService checkout, OrderService orders) {
        this.checkout = checkout;
        this.orders = orders;
    }

    /** 201 for a new order; 200 with the original order when the key was already used. */
    @PostMapping("/api/orders")
    @PreAuthorize("hasRole('CUSTOMER')")
    ResponseEntity<OrderView> checkout(@RequestHeader(name = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody CheckoutRequest req, @AuthenticationPrincipal Jwt jwt) {
        var result = checkout.checkout(CurrentUser.of(jwt), key, req);
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .header("Idempotent-Replayed", String.valueOf(result.replayed()))
                .body(result.order());
    }

    @GetMapping("/api/orders")
    PageResponse<OrderView> mine(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size, @AuthenticationPrincipal Jwt jwt) {
        return orders.mine(CurrentUser.of(jwt), Math.max(page, 0), Math.clamp(size, 1, 50));
    }

    @GetMapping("/api/orders/{id}")
    OrderView get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return orders.get(id, CurrentUser.of(jwt));
    }

    @PostMapping("/api/orders/{id}/status")
    OrderView transition(@PathVariable UUID id, @Valid @RequestBody TransitionRequest req, @AuthenticationPrincipal Jwt jwt) {
        return orders.transition(id, req.status(), CurrentUser.of(jwt));
    }

    @GetMapping("/api/owner/orders")
    List<OrderView> kitchen(@RequestParam(defaultValue = "true") boolean active, @AuthenticationPrincipal Jwt jwt) {
        return orders.kitchen(CurrentUser.of(jwt), active);
    }
}
