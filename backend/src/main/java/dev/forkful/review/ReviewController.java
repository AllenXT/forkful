package dev.forkful.review;

import dev.forkful.auth.CurrentUser;
import dev.forkful.common.PageResponse;
import dev.forkful.review.ReviewService.ReviewRequest;
import dev.forkful.review.ReviewService.ReviewView;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReviewController {
    private final ReviewService reviews;

    public ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @PostMapping("/api/orders/{orderId}/review")
    @PreAuthorize("hasRole('CUSTOMER')")
    @ResponseStatus(HttpStatus.CREATED)
    ReviewView review(@PathVariable UUID orderId, @Valid @RequestBody ReviewRequest req, @AuthenticationPrincipal Jwt jwt) {
        return reviews.review(orderId, req, CurrentUser.of(jwt));
    }

    @GetMapping("/api/restaurants/{slug}/reviews")
    PageResponse<ReviewView> list(@PathVariable String slug, @RequestParam(defaultValue = "0") int page) {
        return reviews.forRestaurant(slug, Math.max(page, 0));
    }
}
