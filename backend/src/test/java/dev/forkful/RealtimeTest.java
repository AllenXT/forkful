package dev.forkful;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Type;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/**
 * The whole event path: order change -> outbox row (same transaction) ->
 * relay -> Kafka -> consumer -> STOMP over WebSocket -> browser.
 */
class RealtimeTest extends IntegrationTest {
    @Autowired JdbcTemplate jdbc;

    private StompSession connect(Client who) throws Exception {
        var client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new JacksonJsonMessageConverter());
        var headers = new StompHeaders();
        headers.add("Authorization", "Bearer " + who.accessToken);
        return client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), headers,
                new StompSessionHandlerAdapter() {}).get(10, TimeUnit.SECONDS);
    }

    @SuppressWarnings("unchecked")
    private BlockingQueue<Map<String, Object>> subscribe(StompSession session, String destination) {
        BlockingQueue<Map<String, Object>> inbox = new LinkedBlockingQueue<>();
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                inbox.add((Map<String, Object>) payload);
            }
        });
        return inbox;
    }

    @Test
    void orderEventsReachTheKitchenAndTheCustomerLive() throws Exception {
        Shop shop = new Shop();
        Client customer = signUp("CUSTOMER");
        var kitchen = subscribe(connect(shop.owner), "/topic/restaurants/" + shop.restaurant.getId() + "/orders");
        var mine = subscribe(connect(customer), "/user/queue/orders");
        Thread.sleep(300); // let the subscriptions register

        customer.setQty(shop.item("Tea"), 2);
        String orderId = customer.checkout(UUID.randomUUID().toString(), "tok_visa").text("id");

        var placed = kitchen.poll(20, TimeUnit.SECONDS);
        assertThat(placed).isNotNull();
        assertThat(placed).containsEntry("type", "OrderPlaced").containsEntry("orderId", orderId);
        assertThat(mine.poll(20, TimeUnit.SECONDS)).containsEntry("status", "PLACED");

        shop.owner.post("/api/orders/" + orderId + "/status", Map.of("status", "ACCEPTED"));
        var accepted = mine.poll(20, TimeUnit.SECONDS);
        assertThat(accepted).containsEntry("type", "OrderStatusChanged")
                .containsEntry("status", "ACCEPTED").containsEntry("previousStatus", "PLACED");

        // Every outbox row for this order was relayed and marked published.
        eventually(() -> jdbc.queryForObject(
                "select count(*) from outbox_events where aggregate_id = ?::uuid and published_at is null",
                Integer.class, orderId) == 0, Duration.ofSeconds(10));
    }

    @Test
    void ownersCannotListenToOtherRestaurants() throws Exception {
        Shop mine = new Shop();
        Shop theirs = new Shop();
        StompSession session = connect(mine.owner);
        var spy = subscribe(session, "/topic/restaurants/" + theirs.restaurant.getId() + "/orders");
        // The server answers the forbidden SUBSCRIBE with an ERROR frame and closes the session.
        eventually(() -> !session.isConnected(), Duration.ofSeconds(10));

        Client customer = signUp("CUSTOMER");
        customer.setQty(theirs.item("Tea"), 1);
        customer.checkout(UUID.randomUUID().toString(), "tok_visa");
        assertThat(spy.poll(2, TimeUnit.SECONDS)).isNull();
    }

    @Test
    void connectingWithoutATokenIsRefused() {
        var client = new WebSocketStompClient(new StandardWebSocketClient());
        var future = client.connectAsync("ws://localhost:" + port + "/ws", new StompSessionHandlerAdapter() {});
        try {
            StompSession s = future.get(10, TimeUnit.SECONDS);
            eventually(() -> !s.isConnected(), Duration.ofSeconds(10));
        } catch (Exception expected) {
            // refused before the session was established: also fine
        }
    }
}
