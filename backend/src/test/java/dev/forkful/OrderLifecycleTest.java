package dev.forkful;

import static org.assertj.core.api.Assertions.assertThat;

import dev.forkful.order.MockPaymentGateway;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class OrderLifecycleTest extends IntegrationTest {
    @Autowired MockPaymentGateway payments;

    private String placeOrder(Shop shop, Client customer) {
        customer.setQty(shop.item("Noodles"), 1);
        return customer.checkout(UUID.randomUUID().toString(), "tok_visa").text("id");
    }

    private Res move(Client who, String orderId, String status) {
        return who.post("/api/orders/" + orderId + "/status", Map.of("status", status));
    }

    @Test
    void theRestaurantWalksAnOrderThroughTheKitchen() {
        Shop shop = new Shop();
        Client customer = signUp("CUSTOMER");
        String id = placeOrder(shop, customer);

        var kitchen = shop.owner.get("/api/owner/orders");
        assertThat(kitchen.body().get(0).path("id").asString()).isEqualTo(id);
        assertThat(kitchen.body().get(0).path("allowedTransitions").toString()).contains("ACCEPTED", "REJECTED");

        for (String s : List.of("ACCEPTED", "PREPARING", "READY", "COMPLETED")) {
            Res r = move(shop.owner, id, s);
            assertThat(r.status()).as(s).isEqualTo(200);
            assertThat(r.text("status")).isEqualTo(s);
        }
        Res done = customer.get("/api/orders/" + id);
        assertThat(done.body().path("history").size()).isEqualTo(5); // PLACED + 4 moves
        assertThat(done.body().path("allowedTransitions").size()).isZero();
    }

    @Test
    void theStateMachineRejectsSkipsAndReversals() {
        Shop shop = new Shop();
        Client customer = signUp("CUSTOMER");
        String id = placeOrder(shop, customer);
        Res skip = move(shop.owner, id, "READY"); // PLACED -> READY skips steps
        assertThat(skip.status()).isEqualTo(409);
        assertThat(skip.text("code")).isEqualTo("invalid_transition");

        move(shop.owner, id, "ACCEPTED");
        assertThat(move(shop.owner, id, "PLACED").status()).isEqualTo(409);
    }

    @Test
    void eachRoleMayOnlyMakeItsOwnMoves() {
        Shop shop = new Shop();
        Shop otherShop = new Shop();
        Client customer = signUp("CUSTOMER");
        Client stranger = signUp("CUSTOMER");
        String id = placeOrder(shop, customer);

        assertThat(move(customer, id, "ACCEPTED").status()).isEqualTo(403);          // customers can't accept
        assertThat(stranger.get("/api/orders/" + id).status()).isEqualTo(404);       // others can't even see it
        assertThat(move(otherShop.owner, id, "ACCEPTED").status()).isEqualTo(404);   // nor can other restaurants
        assertThat(otherShop.owner.get("/api/owner/orders").body().size()).isZero();
    }

    @Test
    void customersCanCancelOnlyBeforeTheKitchenAcceptsAndGetRefunded() {
        Shop shop = new Shop();
        Client customer = signUp("CUSTOMER");
        String early = placeOrder(shop, customer);
        Res cancelled = move(customer, early, "CANCELLED");
        assertThat(cancelled.text("status")).isEqualTo("CANCELLED");
        String ref = jdbcPaymentRef(early);
        assertThat(payments.wasRefunded(ref)).isTrue();

        String late = placeOrder(shop, customer);
        move(shop.owner, late, "ACCEPTED");
        assertThat(move(customer, late, "CANCELLED").status()).isEqualTo(409);
    }

    @Test
    void simultaneousAcceptAndRejectCannotBothWin() throws Exception {
        Shop shop = new Shop();
        Client customer = signUp("CUSTOMER");
        String id = placeOrder(shop, customer);
        List<Integer> codes = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            List<Callable<Res>> tasks = List.of(() -> move(shop.owner, id, "ACCEPTED"), () -> move(shop.owner, id, "REJECTED"));
            for (var f : pool.invokeAll(tasks)) codes.add(f.get().status());
        }
        assertThat(codes).containsExactlyInAnyOrder(200, 409);
        String status = customer.get("/api/orders/" + id).text("status");
        assertThat(status).isIn("ACCEPTED", "REJECTED");
        assertThat(customer.get("/api/orders/" + id).body().path("history").size()).isEqualTo(2);
    }

    @Test
    void completedOrdersCanBeReviewedOnceAndUpdateTheRating() {
        Shop shop = new Shop();
        Client customer = signUp("CUSTOMER");
        String id = placeOrder(shop, customer);
        assertThat(customer.post("/api/orders/" + id + "/review", Map.of("rating", 5)).text("code"))
                .isEqualTo("not_completed");
        for (String s : List.of("ACCEPTED", "PREPARING", "READY", "COMPLETED")) move(shop.owner, id, s);

        Res review = customer.post("/api/orders/" + id + "/review", Map.of("rating", 4, "comment", "Great noodles"));
        assertThat(review.status()).isEqualTo(201);
        assertThat(customer.post("/api/orders/" + id + "/review", Map.of("rating", 1)).status()).isEqualTo(409);

        Res detail = new Client().get("/api/restaurants/" + shop.restaurant.getSlug());
        assertThat(detail.body().path("restaurant").path("rating").asString()).isEqualTo("4.0");
        assertThat(new Client().get("/api/restaurants/" + shop.restaurant.getSlug() + "/reviews")
                .body().path("items").get(0).path("comment").asString()).isEqualTo("Great noodles");
    }

    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    private String jdbcPaymentRef(String orderId) {
        return jdbc.queryForObject("select payment_reference from orders where id = ?::uuid", String.class, orderId);
    }
}
