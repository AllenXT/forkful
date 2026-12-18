package dev.forkful.review;

import dev.forkful.auth.CurrentUser;
import dev.forkful.auth.UserRepository;
import dev.forkful.common.ApiException;
import dev.forkful.common.PageResponse;
import dev.forkful.order.OrderDtos.OrderView;
import dev.forkful.order.OrderService;
import dev.forkful.order.OrderStatus;
import dev.forkful.restaurant.RestaurantRepository;
import dev.forkful.restaurant.RestaurantService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {
    private final ReviewRepository reviews;
    private final OrderService orders;
    private final RestaurantRepository restaurants;
    private final RestaurantService restaurantService;
    private final UserRepository users;
    private final Clock clock;

    public ReviewService(ReviewRepository reviews, OrderService orders, RestaurantRepository restaurants,
            RestaurantService restaurantService, UserRepository users, Clock clock) {
        this.reviews = reviews;
        this.orders = orders;
        this.restaurants = restaurants;
        this.restaurantService = restaurantService;
        this.users = users;
        this.clock = clock;
    }

    public record ReviewRequest(@Min(1) @Max(5) int rating, @Size(max = 1000) String comment) {}

    public record ReviewView(UUID id, String author, int rating, String comment, Instant createdAt) {}

    /** Only the customer of a completed order may review it, once. */
    @Transactional
    public ReviewView review(UUID orderId, ReviewRequest req, CurrentUser user) {
        OrderView order = orders.get(orderId, user);
        if (!order.customerId().equals(user.id())) throw ApiException.forbidden("Only the customer can review an order.");
        if (order.status() != OrderStatus.COMPLETED) {
            throw ApiException.conflict("not_completed", "You can review an order once it is completed.");
        }
        if (reviews.existsByOrderId(orderId)) throw ApiException.conflict("already_reviewed", "You already reviewed this order.");
        Review review;
        try {
            review = reviews.saveAndFlush(new Review(orderId, order.restaurant().id(), user.id(), req.rating(),
                    req.comment() == null ? "" : req.comment().trim(), clock.instant()));
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("already_reviewed", "You already reviewed this order.");
        }
        restaurants.addRating(order.restaurant().id(), req.rating());
        restaurants.findById(order.restaurant().id()).ifPresent(restaurantService::evict);
        return toView(review);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewView> forRestaurant(String slug, int page) {
        var r = restaurants.findBySlug(slug).orElseThrow(() -> ApiException.notFound("Restaurant"));
        return PageResponse.of(reviews.findByRestaurantIdOrderByCreatedAtDesc(r.getId(), PageRequest.of(page, 10)),
                this::toView);
    }

    private ReviewView toView(Review r) {
        String author = users.findById(r.getCustomerId()).map(u -> u.getFullName().split(" ")[0]).orElse("Someone");
        return new ReviewView(r.getId(), author, r.getRating(), r.getComment(), r.getCreatedAt());
    }
}
