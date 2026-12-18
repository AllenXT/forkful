package dev.forkful.restaurant;

import dev.forkful.auth.CurrentUser;
import dev.forkful.common.PageResponse;
import dev.forkful.restaurant.RestaurantDtos.MenuItemRequest;
import dev.forkful.restaurant.RestaurantDtos.MenuItemView;
import dev.forkful.restaurant.RestaurantDtos.RestaurantDetail;
import dev.forkful.restaurant.RestaurantDtos.RestaurantSummary;
import dev.forkful.restaurant.RestaurantDtos.RestaurantUpdate;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RestaurantController {
    private final RestaurantService service;

    public RestaurantController(RestaurantService service) {
        this.service = service;
    }

    @GetMapping("/api/restaurants")
    PageResponse<RestaurantSummary> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String cuisine,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 50), Sort.by("name"));
        var result = service.search(q, cuisine, pageable);
        return new PageResponse<>(result.getContent(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @GetMapping("/api/restaurants/cuisines")
    List<String> cuisines() {
        return service.cuisines();
    }

    @GetMapping("/api/restaurants/{slug}")
    RestaurantDetail detail(@PathVariable String slug) {
        return service.detail(slug);
    }

    // --- owner endpoints (ROLE_OWNER enforced in SecurityConfig) ---------

    @GetMapping("/api/owner/restaurants")
    List<RestaurantSummary> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.mine(CurrentUser.of(jwt));
    }

    @PatchMapping("/api/owner/restaurants/{id}")
    RestaurantSummary update(@PathVariable UUID id, @Valid @RequestBody RestaurantUpdate req, @AuthenticationPrincipal Jwt jwt) {
        return service.update(id, req, CurrentUser.of(jwt));
    }

    @GetMapping("/api/owner/restaurants/{id}/menu")
    List<MenuItemView> menu(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return service.ownerMenu(id, CurrentUser.of(jwt));
    }

    @PostMapping("/api/owner/restaurants/{id}/menu")
    @ResponseStatus(HttpStatus.CREATED)
    MenuItemView addItem(@PathVariable UUID id, @Valid @RequestBody MenuItemRequest req, @AuthenticationPrincipal Jwt jwt) {
        return service.addItem(id, req, CurrentUser.of(jwt));
    }

    @PutMapping("/api/owner/restaurants/{id}/menu/{itemId}")
    MenuItemView updateItem(@PathVariable UUID id, @PathVariable UUID itemId, @Valid @RequestBody MenuItemRequest req,
            @AuthenticationPrincipal Jwt jwt) {
        return service.updateItem(id, itemId, req, CurrentUser.of(jwt));
    }

    @DeleteMapping("/api/owner/restaurants/{id}/menu/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteItem(@PathVariable UUID id, @PathVariable UUID itemId, @AuthenticationPrincipal Jwt jwt) {
        service.deleteItem(id, itemId, CurrentUser.of(jwt));
    }
}
