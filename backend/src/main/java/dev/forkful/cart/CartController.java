package dev.forkful.cart;

import dev.forkful.auth.CurrentUser;
import dev.forkful.cart.CartService.CartView;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cart")
@PreAuthorize("hasRole('CUSTOMER')")
public class CartController {
    private final CartService carts;

    public CartController(CartService carts) {
        this.carts = carts;
    }

    public record QuantityRequest(@Min(0) @Max(99) int quantity) {}

    @GetMapping
    CartView get(@AuthenticationPrincipal Jwt jwt) {
        return carts.view(CurrentUser.of(jwt).id());
    }

    @PutMapping("/items/{menuItemId}")
    CartView set(@PathVariable UUID menuItemId, @RequestBody QuantityRequest req,
            @RequestParam(defaultValue = "false") boolean replace, @AuthenticationPrincipal Jwt jwt) {
        return carts.setQuantity(CurrentUser.of(jwt).id(), menuItemId, req.quantity(), replace);
    }

    @DeleteMapping
    CartView clear(@AuthenticationPrincipal Jwt jwt) {
        return carts.clear(CurrentUser.of(jwt).id());
    }
}
