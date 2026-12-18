package dev.forkful;

import static org.assertj.core.api.Assertions.assertThat;

import dev.forkful.order.MockPaymentGateway;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class CheckoutTest extends IntegrationTest {

    private static BigDecimal money(Res r, String field) {
        return new BigDecimal(r.body().path(field).asString());
    }

    @Test
    void cartIsPricedOnTheServerWithExactDecimalMath() {
        Shop shop = new Shop();
        Client c = signUp("CUSTOMER");
        c.setQty(shop.item("Noodles"), 2);   // 2 x 12.50
        c.setQty(shop.item("Dumplings"), 1); // 1 x 8.25
        Res cart = c.setQty(shop.item("Tea"), 3); // 3 x 3.10 (a classic float trap)

        assertThat(money(cart, "subtotal")).isEqualByComparingTo("42.55");
        assertThat(money(cart, "deliveryFee")).isEqualByComparingTo("2.99");
        assertThat(money(cart, "tax")).isEqualByComparingTo("3.72");   // 42.55 x 8.75% = 3.723125
        assertThat(money(cart, "total")).isEqualByComparingTo("49.26");
        assertThat(cart.body().path("itemCount").asInt()).isEqualTo(6);

        assertThat(c.setQty(shop.item("Tea"), 0).body().path("lines").size()).isEqualTo(2); // 0 removes
    }

    @Test
    void cartHoldsOneRestaurantAtATime() {
        Shop a = new Shop();
        Shop b = new Shop();
        Client c = signUp("CUSTOMER");
        c.setQty(a.item("Noodles"), 1);
        Res other = c.setQty(b.item("Tea"), 1);
        assertThat(other.status()).isEqualTo(409);
        assertThat(other.text("code")).isEqualTo("different_restaurant");

        Res replaced = c.put("/api/cart/items/" + b.item("Tea") + "?replace=true", java.util.Map.of("quantity", 1));
        assertThat(replaced.body().path("restaurant").path("id").asString()).isEqualTo(b.restaurant.getId().toString());
        assertThat(replaced.body().path("lines").size()).isEqualTo(1);
    }

    @Test
    void concurrentCartEditsAreNotLost() throws Exception {
        Shop shop = new Shop();
        Client c = signUp("CUSTOMER");
        c.setQty(shop.item("Tea"), 1); // create the cart first
        // Three different items updated at the same moment: optimistic locking
        // detects the conflicts and the service retries, so none is lost.
        try (var pool = Executors.newFixedThreadPool(3)) {
            List<Future<Res>> fs = new ArrayList<>();
            for (String name : List.of("Noodles", "Dumplings", "Tea")) {
                fs.add(pool.submit(() -> c.setQty(shop.item(name), 5)));
            }
            for (var f : fs) assertThat(f.get().status()).isEqualTo(200);
        }
        Res cart = c.get("/api/cart");
        assertThat(cart.body().path("itemCount").asInt()).isEqualTo(15);
    }

    @Test
    void checkoutCreatesAnOrderSnapshotAndEmptiesTheCart() {
        Shop shop = new Shop();
        Client c = signUp("CUSTOMER");
        c.setQty(shop.item("Noodles"), 2);
        Res order = c.checkout(UUID.randomUUID().toString(), "tok_visa");
        assertThat(order.status()).isEqualTo(201);
        assertThat(order.text("status")).isEqualTo("PLACED");
        assertThat(money(order, "total")).isEqualByComparingTo("30.18"); // 25.00 + 2.99 + 2.19
        assertThat(order.body().path("allowedTransitions").toString()).contains("CANCELLED");
        assertThat(c.get("/api/cart").body().path("lines").size()).isZero();

        // A later menu price change does not rewrite the order.
        var item = shop.items.get("Noodles");
        item.update("Main", "Noodles", "", new BigDecimal("99.00"), null, true);
        menuItems.save(item);
        Res again = c.get("/api/orders/" + order.text("id"));
        assertThat(money(again, "total")).isEqualByComparingTo("30.18");
    }

    @Test
    void retryingWithTheSameIdempotencyKeyNeverOrdersTwice() {
        Shop shop = new Shop();
        Client c = signUp("CUSTOMER");
        c.setQty(shop.item("Tea"), 1);
        String key = UUID.randomUUID().toString();
        Res first = c.checkout(key, "tok_visa");
        Res retry = c.checkout(key, "tok_visa"); // e.g. the response was lost and the app retried
        assertThat(first.status()).isEqualTo(201);
        assertThat(retry.status()).isEqualTo(200);
        assertThat(retry.headers().firstValue("Idempotent-Replayed")).hasValue("true");
        assertThat(retry.text("id")).isEqualTo(first.text("id"));
        assertThat(c.get("/api/orders").body().path("totalItems").asInt()).isEqualTo(1);
    }

    @Test
    void concurrentDoubleSubmitsWithOneKeyCreateOneOrder() throws Exception {
        Shop shop = new Shop();
        Client c = signUp("CUSTOMER");
        c.setQty(shop.item("Dumplings"), 2);
        String key = UUID.randomUUID().toString();
        Set<String> ids = new HashSet<>();
        try (var pool = Executors.newFixedThreadPool(5)) {
            List<Callable<Res>> tasks = new ArrayList<>();
            for (int i = 0; i < 5; i++) tasks.add(() -> c.checkout(key, "tok_visa"));
            for (var f : pool.invokeAll(tasks)) {
                Res r = f.get();
                if (r.status() == 200 || r.status() == 201) ids.add(r.text("id"));
            }
        }
        assertThat(ids).hasSize(1);
        assertThat(c.get("/api/orders").body().path("totalItems").asInt()).isEqualTo(1);
    }

    @Test
    void declinedCardsUnavailableItemsAndMissingKeysAreRejected() {
        Shop shop = new Shop();
        Client c = signUp("CUSTOMER");
        c.setQty(shop.item("Noodles"), 1);

        assertThat(c.checkout(null, "tok_visa").text("code")).isEqualTo("idempotency_key_required");

        Res declined = c.checkout(UUID.randomUUID().toString(), MockPaymentGateway.DECLINED_TOKEN);
        assertThat(declined.status()).isEqualTo(402);
        assertThat(c.get("/api/cart").body().path("lines").size()).isEqualTo(1); // cart kept

        var item = shop.items.get("Noodles");
        item.update("Main", "Noodles", "", item.getPrice(), null, false); // sold out
        menuItems.save(item);
        Res soldOut = c.checkout(UUID.randomUUID().toString(), "tok_visa");
        assertThat(soldOut.status()).isEqualTo(409);
        assertThat(soldOut.text("code")).isEqualTo("item_unavailable");
    }

    @Test
    void emptyCartsAndClosedRestaurantsCannotCheckOut() {
        Shop shop = new Shop();
        Client c = signUp("CUSTOMER");
        assertThat(c.checkout(UUID.randomUUID().toString(), "tok_visa").text("code")).isEqualTo("cart_empty");

        c.setQty(shop.item("Tea"), 1);
        shop.owner.patch("/api/owner/restaurants/" + shop.restaurant.getId(), java.util.Map.of("open", false));
        Res closed = c.checkout(UUID.randomUUID().toString(), "tok_visa");
        assertThat(closed.text("code")).isEqualTo("restaurant_closed");
    }

    @Test
    void ownersCannotUseTheCustomerCart() {
        Shop shop = new Shop();
        assertThat(shop.owner.setQty(shop.item("Tea"), 1).status()).isEqualTo(403);
    }
}
