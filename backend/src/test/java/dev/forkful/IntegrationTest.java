package dev.forkful;

import static org.assertj.core.api.Assertions.assertThat;

import dev.forkful.auth.UserRepository;
import dev.forkful.restaurant.MenuItem;
import dev.forkful.restaurant.MenuItemRepository;
import dev.forkful.restaurant.Restaurant;
import dev.forkful.restaurant.RestaurantRepository;
import java.math.BigDecimal;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base for end-to-end API tests: the real app on a random port, backed by
 * Postgres, Kafka and Redis in containers (shared by all test classes), and
 * driven over HTTP like a browser would.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTest {
    @Value("${local.server.port}")
    protected int port;

    @Autowired protected JsonMapper json;
    @Autowired protected UserRepository users;
    @Autowired protected RestaurantRepository restaurants;
    @Autowired protected MenuItemRepository menuItems;

    protected record Res(int status, JsonNode body, HttpHeaders headers) {
        public String text(String field) {
            return body.path(field).asString();
        }
    }

    /** One browser: its own cookie jar (refresh token) and access token. */
    protected class Client {
        final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        public String accessToken;
        public UUID id;
        public String email;

        public Res call(String method, String path, Object body, Map<String, String> headers) {
            try {
                var b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .timeout(Duration.ofSeconds(20))
                        .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                        .header("Content-Type", "application/json");
                if (accessToken != null) b.header("Authorization", "Bearer " + accessToken);
                headers.forEach(b::header);
                HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
                JsonNode node = r.body().isBlank() ? json.createObjectNode() : json.readTree(r.body());
                return new Res(r.statusCode(), node, r.headers());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }

        public Res get(String path) { return call("GET", path, null, Map.of()); }
        public Res post(String path, Object body) { return call("POST", path, body, Map.of()); }
        public Res put(String path, Object body) { return call("PUT", path, body, Map.of()); }
        public Res patch(String path, Object body) { return call("PATCH", path, body, Map.of()); }
        public Res delete(String path) { return call("DELETE", path, null, Map.of()); }

        public Res checkout(String idempotencyKey, String paymentToken) {
            return call("POST", "/api/orders",
                    Map.of("deliveryAddress", "1 Test Street", "paymentToken", paymentToken),
                    idempotencyKey == null ? Map.of() : Map.of("Idempotency-Key", idempotencyKey));
        }

        public Res setQty(UUID item, int qty) {
            return put("/api/cart/items/" + item, Map.of("quantity", qty));
        }
    }

    protected Client signUp(String role) {
        Client c = new Client();
        c.email = role.toLowerCase() + "-" + UUID.randomUUID() + "@example.com";
        Res r = c.post("/api/auth/register",
                Map.of("email", c.email, "password", "correct-horse", "fullName", "Test " + role, "role", role));
        assertThat(r.status()).isEqualTo(201);
        c.accessToken = r.body().path("accessToken").asString();
        c.id = UUID.fromString(r.body().path("user").path("id").asString());
        return c;
    }

    /** An owner with one open restaurant and a small menu. */
    protected class Shop {
        public final Client owner = signUp("OWNER");
        public final Restaurant restaurant;
        public final Map<String, MenuItem> items = new LinkedHashMap<>();

        public Shop() {
            restaurant = restaurants.save(new Restaurant(owner.id, "shop-" + UUID.randomUUID(), "Test Kitchen",
                    "Testing", "", "1 Main St", 20, new BigDecimal("2.99")));
            int i = 0;
            for (var e : List.of(Map.entry("Noodles", "12.50"), Map.entry("Dumplings", "8.25"), Map.entry("Tea", "3.10"))) {
                items.put(e.getKey(), menuItems.save(new MenuItem(restaurant.getId(), "Main", e.getKey(), "",
                        new BigDecimal(e.getValue()), i++)));
            }
        }

        public UUID item(String name) {
            return items.get(name).getId();
        }
    }

    protected static void eventually(BooleanSupplier condition, Duration timeout) throws InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) throw new AssertionError("condition not met within " + timeout);
            Thread.sleep(50);
        }
    }
}
