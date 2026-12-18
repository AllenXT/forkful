package dev.forkful.demo;

import dev.forkful.auth.Role;
import dev.forkful.auth.User;
import dev.forkful.auth.UserRepository;
import dev.forkful.restaurant.MenuItem;
import dev.forkful.restaurant.MenuItemRepository;
import dev.forkful.restaurant.Restaurant;
import dev.forkful.restaurant.RestaurantRepository;
import java.math.BigDecimal;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fills an empty database with fictional restaurants and demo accounts.
 * Only runs with the "demo" profile, and only once (skipped if users exist).
 * All names are made up; images are drawn by the web app.
 */
@Component
@Profile("demo")
class DemoData implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoData.class);
    static final String PASSWORD = "forkful-demo";

    private final UserRepository users;
    private final RestaurantRepository restaurants;
    private final MenuItemRepository menu;
    private final PasswordEncoder encoder;

    DemoData(UserRepository users, RestaurantRepository restaurants, MenuItemRepository menu, PasswordEncoder encoder) {
        this.users = users;
        this.restaurants = restaurants;
        this.menu = menu;
        this.encoder = encoder;
    }

    record Dish(String category, String name, String description, String price) {}

    record Place(String slug, String name, String cuisine, String description, String address, int prep, String fee,
            List<Dish> dishes) {}

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) return;
        String hash = encoder.encode(PASSWORD);
        users.save(new User("diner@forkful.dev", hash, "Dana Diner", Role.CUSTOMER));
        users.save(new User("admin@forkful.dev", hash, "Ada Admin", Role.ADMIN));
        User chefLi = users.save(new User("li@forkful.dev", hash, "Li Wen", Role.OWNER));
        User chefMarco = users.save(new User("marco@forkful.dev", hash, "Marco Ricci", Role.OWNER));
        User chefSofia = users.save(new User("sofia@forkful.dev", hash, "Sofia Reyes", Role.OWNER));

        create(chefLi, new Place("golden-noodle-house", "Golden Noodle House", "Chinese",
                "Hand-pulled noodles and Sichuan classics, made to order.", "120 Lantern St", 18, "2.99", List.of(
                new Dish("Noodles", "Dan Dan Noodles", "Chili oil, ground pork, preserved greens, peanuts.", "13.50"),
                new Dish("Noodles", "Beef Noodle Soup", "Braised shank in a 12-hour broth.", "16.00"),
                new Dish("Mains", "Mapo Tofu", "Silken tofu, fermented bean paste, Sichuan pepper.", "15.00"),
                new Dish("Mains", "Kung Pao Chicken", "Wok-tossed with dried chilies and peanuts.", "16.25"),
                new Dish("Starters", "Scallion Pancake", "Flaky, crisp, with ginger soy dip.", "7.50"),
                new Dish("Starters", "Pork Dumplings (8)", "Pan-fried, black vinegar dip.", "9.25"),
                new Dish("Sides", "Jasmine Rice", "", "2.50"))));
        create(chefLi, new Place("seoul-bowl", "Seoul Bowl", "Korean",
                "Sizzling stone bowls and homestyle stews.", "88 Maple Ave", 22, "3.49", List.of(
                new Dish("Bowls", "Bibimbap", "Rice, seasoned vegetables, egg, gochujang.", "15.50"),
                new Dish("Bowls", "Bulgogi Bowl", "Soy-marinated grilled beef over rice.", "18.00"),
                new Dish("Stews", "Kimchi Jjigae", "Aged kimchi, pork belly, tofu.", "14.75"),
                new Dish("Sides", "Japchae", "Sweet potato glass noodles with vegetables.", "13.00"),
                new Dish("Sides", "Tteokbokki", "Spicy rice cakes.", "10.50"))));
        create(chefMarco, new Place("brick-and-basil", "Brick & Basil", "Pizza",
                "Neapolitan pies from a wood-fired oven.", "5 Oven Lane", 15, "1.99", List.of(
                new Dish("Pizza", "Margherita", "San Marzano tomato, fior di latte, basil.", "14.00"),
                new Dish("Pizza", "Pepperoni", "Cup-and-char pepperoni, oregano.", "16.00"),
                new Dish("Pizza", "Funghi", "Roasted mushrooms, thyme, taleggio.", "17.00"),
                new Dish("Starters", "Garlic Knots", "With marinara.", "6.50"),
                new Dish("Salads", "Caesar Salad", "Romaine, parmesan, sourdough crumbs.", "9.75"),
                new Dish("Desserts", "Tiramisu", "Espresso-soaked ladyfingers, mascarpone.", "7.00"))));
        create(chefMarco, new Place("smash-shack", "Smash Shack", "Burgers",
                "Crispy-edged smash burgers and hand-cut fries.", "301 Grill Rd", 12, "2.49", List.of(
                new Dish("Burgers", "Classic Smash", "Two thin patties, American cheese, house sauce.", "11.25"),
                new Dish("Burgers", "Double Bacon Smash", "Four patties, bacon, pickles.", "14.50"),
                new Dish("Burgers", "Crispy Chicken Sandwich", "Buttermilk-fried thigh, slaw.", "12.75"),
                new Dish("Sides", "Hand-cut Fries", "", "4.75"),
                new Dish("Drinks", "Vanilla Milkshake", "", "6.50"))));
        create(chefSofia, new Place("taqueria-sol", "Taqueria Sol", "Mexican",
                "Street tacos on fresh corn tortillas.", "47 Sunset Blvd", 14, "1.49", List.of(
                new Dish("Tacos", "Al Pastor Tacos (3)", "Spit-roasted pork, pineapple, cilantro.", "11.50"),
                new Dish("Tacos", "Fish Tacos (3)", "Beer-battered cod, chipotle crema.", "12.75"),
                new Dish("Burritos", "Carne Asada Burrito", "Grilled steak, rice, beans, salsa roja.", "13.75"),
                new Dish("Sides", "Chips & Guacamole", "", "7.25"),
                new Dish("Sides", "Elote", "Grilled corn, cotija, lime.", "5.50"),
                new Dish("Drinks", "Horchata", "", "4.50"))));
        create(chefSofia, new Place("the-green-fork", "The Green Fork", "Healthy",
                "Seasonal salads and grain bowls.", "9 Garden Way", 10, "0.99", List.of(
                new Dish("Bowls", "Harvest Bowl", "Farro, roasted squash, kale, tahini.", "13.25"),
                new Dish("Salads", "Quinoa Crunch Salad", "Quinoa, cucumber, edamame, sesame.", "12.50"),
                new Dish("Toasts", "Avocado Toast", "Sourdough, chili flakes, lemon.", "9.75"),
                new Dish("Drinks", "Green Smoothie", "Spinach, mango, banana.", "7.00"))));
        log.info("Demo data loaded. Log in as diner@forkful.dev / {} (customer) or li@forkful.dev (owner).", PASSWORD);
    }

    private void create(User owner, Place p) {
        Restaurant r = restaurants.save(new Restaurant(owner.getId(), p.slug(), p.name(), p.cuisine(), p.description(),
                p.address(), p.prep(), new BigDecimal(p.fee())));
        int i = 0;
        for (Dish d : p.dishes()) {
            menu.save(new MenuItem(r.getId(), d.category(), d.name(), d.description(), new BigDecimal(d.price()), i++));
        }
    }
}
