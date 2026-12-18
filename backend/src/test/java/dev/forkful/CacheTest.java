package dev.forkful;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

class CacheTest extends IntegrationTest {
    @Autowired StringRedisTemplate redis;

    @Test
    void restaurantPagesAreCachedInRedisAndEvictedWhenTheMenuChanges() {
        Shop shop = new Shop();
        String slug = shop.restaurant.getSlug();
        String key = "forkful:restaurant-detail::" + slug;
        Client visitor = new Client();

        assertThat(redis.hasKey(key)).isFalse();
        visitor.get("/api/restaurants/" + slug);
        assertThat(redis.hasKey(key)).isTrue();
        assertThat(redis.opsForValue().get(key)).contains("\"Noodles\""); // stored as readable JSON

        Res update = shop.owner.put("/api/owner/restaurants/" + shop.restaurant.getId() + "/menu/" + shop.item("Tea"),
                Map.of("category", "Drinks", "name", "Oolong Tea", "price", "3.50", "available", true));
        assertThat(update.status()).isEqualTo(200);
        assertThat(redis.hasKey(key)).isFalse();

        Res fresh = visitor.get("/api/restaurants/" + slug);
        assertThat(fresh.body().toString()).contains("Oolong Tea").contains("Drinks");
    }

    @Test
    void ownersCanOnlyEditTheirOwnMenus() {
        Shop mine = new Shop();
        Shop theirs = new Shop();
        Res r = mine.owner.post("/api/owner/restaurants/" + theirs.restaurant.getId() + "/menu",
                Map.of("category", "X", "name", "Sneaky", "price", "1.00", "available", true));
        assertThat(r.status()).isEqualTo(403);
        Client customer = signUp("CUSTOMER");
        assertThat(customer.get("/api/owner/restaurants").status()).isEqualTo(403);
    }
}
