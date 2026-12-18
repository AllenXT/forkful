package dev.forkful;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class AuthFlowTest extends IntegrationTest {

    private static String refreshCookie(Res r) {
        return r.headers().allValues("Set-Cookie").stream().filter(c -> c.startsWith("forkful_refresh=")).findFirst()
                .orElseThrow();
    }

    @Test
    void registerIssuesAccessTokenAndAHardenedRefreshCookie() {
        Client c = new Client();
        Res r = c.post("/api/auth/register", Map.of("email", "Jane.Doe@Example.com", "password", "correct-horse",
                "fullName", "Jane Doe", "role", "CUSTOMER"));
        assertThat(r.status()).isEqualTo(201);
        assertThat(r.body().path("user").path("email").asString()).isEqualTo("jane.doe@example.com");
        assertThat(r.body().path("expiresIn").asLong()).isEqualTo(900);
        String cookie = refreshCookie(r);
        assertThat(cookie).contains("HttpOnly").contains("SameSite=Strict").contains("Path=/api/auth");

        c.accessToken = r.text("accessToken");
        assertThat(c.get("/api/auth/me").body().path("role").asString()).isEqualTo("CUSTOMER");
    }

    @Test
    void rejectsDuplicatesBadInputAndSelfServiceAdmins() {
        Client a = signUp("CUSTOMER");
        Res dup = new Client().post("/api/auth/register",
                Map.of("email", a.email.toUpperCase(), "password", "correct-horse", "fullName", "X", "role", "CUSTOMER"));
        assertThat(dup.status()).isEqualTo(409);
        assertThat(dup.text("code")).isEqualTo("email_taken");

        Res invalid = new Client().post("/api/auth/register",
                Map.of("email", "not-an-email", "password", "short", "fullName", "", "role", "CUSTOMER"));
        assertThat(invalid.status()).isEqualTo(400);
        assertThat(invalid.text("code")).isEqualTo("validation_error");
        assertThat(invalid.body().path("errors").size()).isEqualTo(3);

        Res admin = new Client().post("/api/auth/register",
                Map.of("email", "boss@example.com", "password", "correct-horse", "fullName", "Boss", "role", "ADMIN"));
        assertThat(admin.status()).isEqualTo(400);
    }

    @Test
    void loginFailsWithTheSameMessageForUnknownEmailAndWrongPassword() {
        Client a = signUp("CUSTOMER");
        Res wrong = new Client().post("/api/auth/login", Map.of("email", a.email, "password", "nope-nope"));
        Res unknown = new Client().post("/api/auth/login", Map.of("email", "ghost@example.com", "password", "nope-nope"));
        assertThat(wrong.status()).isEqualTo(401);
        assertThat(unknown.status()).isEqualTo(401);
        assertThat(wrong.text("detail")).isEqualTo(unknown.text("detail"));
        assertThat(new Client().post("/api/auth/login", Map.of("email", a.email, "password", "correct-horse")).status())
                .isEqualTo(200);
    }

    @Test
    void protectedEndpointsNeedAValidToken() {
        Client anon = new Client();
        assertThat(anon.get("/api/orders").status()).isEqualTo(401);
        anon.accessToken = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ4In0.forged";
        assertThat(anon.get("/api/orders").status()).isEqualTo(401);
        // A bad token is rejected even on public endpoints; no token at all is fine there.
        assertThat(anon.get("/api/restaurants").status()).isEqualTo(401);
        assertThat(new Client().get("/api/restaurants").status()).isEqualTo(200);
    }

    @Test
    void refreshRotatesTokensAndReuseRevokesTheWholeFamily() {
        Client c = signUp("CUSTOMER");
        // The cookie jar sends the refresh cookie automatically.
        Res first = c.post("/api/auth/refresh", null);
        assertThat(first.status()).isEqualTo(200);
        String stolen = refreshCookie(first).split(";")[0];

        Res second = c.post("/api/auth/refresh", null);
        assertThat(second.status()).isEqualTo(200);
        assertThat(refreshCookie(second).split(";")[0]).isNotEqualTo(stolen);

        // An attacker (another browser) replays the already-rotated token...
        Res replay = new Client().call("POST", "/api/auth/refresh", null, Map.of("Cookie", stolen));
        assertThat(replay.status()).isEqualTo(401);
        // ...which revokes the family: the legitimate, newest token stops working too.
        assertThat(c.post("/api/auth/refresh", null).status()).isEqualTo(401);
    }

    @Test
    void logoutRevokesTheRefreshToken() {
        Client c = signUp("CUSTOMER");
        assertThat(c.post("/api/auth/logout", null).status()).isEqualTo(204);
        assertThat(c.post("/api/auth/refresh", null).status()).isEqualTo(401);
    }
}
