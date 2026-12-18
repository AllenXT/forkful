package dev.forkful.restaurant;

import dev.forkful.auth.CurrentUser;
import dev.forkful.common.ApiException;
import dev.forkful.restaurant.RestaurantDtos.MenuItemRequest;
import dev.forkful.restaurant.RestaurantDtos.MenuItemView;
import dev.forkful.restaurant.RestaurantDtos.MenuSection;
import dev.forkful.restaurant.RestaurantDtos.RestaurantDetail;
import dev.forkful.restaurant.RestaurantDtos.RestaurantSummary;
import dev.forkful.restaurant.RestaurantDtos.RestaurantUpdate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RestaurantService {
    public static final String DETAIL_CACHE = "restaurant-detail";

    private final RestaurantRepository restaurants;
    private final MenuItemRepository menuItems;
    private final CacheManager caches;

    public RestaurantService(RestaurantRepository restaurants, MenuItemRepository menuItems, CacheManager caches) {
        this.restaurants = restaurants;
        this.menuItems = menuItems;
        this.caches = caches;
    }

    @Transactional(readOnly = true)
    public Page<RestaurantSummary> search(String query, String cuisine, Pageable pageable) {
        Specification<Restaurant> spec = (root, q, cb) -> cb.conjunction();
        if (cuisine != null && !cuisine.isBlank()) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("cuisine"), cuisine));
        }
        if (query != null && !query.isBlank()) {
            String like = "%" + query.trim().toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            spec = spec.and((root, q, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), like, '\\'),
                    cb.like(cb.lower(root.get("cuisine")), like, '\\'),
                    cb.like(cb.lower(root.get("description")), like, '\\')));
        }
        return restaurants.findAll(spec, pageable).map(RestaurantSummary::of);
    }

    @Transactional(readOnly = true)
    public List<String> cuisines() {
        return restaurants.findCuisines();
    }

    /**
     * Cache-aside in Redis: the first request builds the page from Postgres,
     * later ones (on any instance) read it from Redis until it is evicted by
     * an owner's change or expires (10 min TTL).
     */
    @Cacheable(cacheNames = DETAIL_CACHE, key = "#slug")
    @Transactional(readOnly = true)
    public RestaurantDetail detail(String slug) {
        Restaurant r = restaurants.findBySlug(slug).orElseThrow(() -> ApiException.notFound("Restaurant"));
        Map<String, List<MenuItemView>> sections = new LinkedHashMap<>();
        for (MenuItem m : menuItems.findByRestaurantIdOrderByPositionAscNameAsc(r.getId())) {
            sections.computeIfAbsent(m.getCategory(), k -> new java.util.ArrayList<>()).add(MenuItemView.of(m));
        }
        List<MenuSection> menu = sections.entrySet().stream()
                .map(e -> new MenuSection(e.getKey(), e.getValue())).toList();
        return new RestaurantDetail(RestaurantSummary.of(r), r.getAddress(), menu);
    }

    // --- owner side -----------------------------------------------------

    @Transactional(readOnly = true)
    public List<RestaurantSummary> mine(CurrentUser user) {
        return restaurants.findByOwnerIdOrderByName(user.id()).stream().map(RestaurantSummary::of).toList();
    }

    /** Loads a restaurant the caller may manage; ownership is checked on every write. */
    public Restaurant owned(UUID restaurantId, CurrentUser user) {
        Restaurant r = restaurants.findById(restaurantId).orElseThrow(() -> ApiException.notFound("Restaurant"));
        if (!user.isAdmin() && !r.getOwnerId().equals(user.id())) {
            throw ApiException.forbidden("This is not your restaurant.");
        }
        return r;
    }

    @Transactional
    public RestaurantSummary update(UUID restaurantId, RestaurantUpdate req, CurrentUser user) {
        Restaurant r = owned(restaurantId, user);
        if (req.open() != null) r.setOpen(req.open());
        if (req.prepMinutes() != null) r.setPrepMinutes(req.prepMinutes());
        if (req.description() != null) r.setDescription(req.description());
        evict(r);
        return RestaurantSummary.of(r);
    }

    @Transactional
    public MenuItemView addItem(UUID restaurantId, MenuItemRequest req, CurrentUser user) {
        Restaurant r = owned(restaurantId, user);
        int position = menuItems.findByRestaurantIdOrderByPositionAscNameAsc(restaurantId).size();
        MenuItem m = new MenuItem(r.getId(), req.category(), req.name(), nz(req.description()), req.price(), position);
        m.update(req.category(), req.name(), nz(req.description()), req.price(), req.imageUrl(), req.available());
        menuItems.save(m);
        evict(r);
        return MenuItemView.of(m);
    }

    @Transactional
    public MenuItemView updateItem(UUID restaurantId, UUID itemId, MenuItemRequest req, CurrentUser user) {
        Restaurant r = owned(restaurantId, user);
        MenuItem m = item(r, itemId);
        m.update(req.category(), req.name(), nz(req.description()), req.price(), req.imageUrl(), req.available());
        evict(r);
        return MenuItemView.of(m);
    }

    @Transactional
    public void deleteItem(UUID restaurantId, UUID itemId, CurrentUser user) {
        Restaurant r = owned(restaurantId, user);
        menuItems.delete(item(r, itemId));
        evict(r);
    }

    @Transactional(readOnly = true)
    public List<MenuItemView> ownerMenu(UUID restaurantId, CurrentUser user) {
        owned(restaurantId, user);
        return menuItems.findByRestaurantIdOrderByPositionAscNameAsc(restaurantId).stream().map(MenuItemView::of).toList();
    }

    private MenuItem item(Restaurant r, UUID itemId) {
        MenuItem m = menuItems.findById(itemId).orElseThrow(() -> ApiException.notFound("Menu item"));
        if (!m.getRestaurantId().equals(r.getId())) throw ApiException.notFound("Menu item");
        return m;
    }

    public void evict(Restaurant r) {
        var cache = caches.getCache(DETAIL_CACHE);
        if (cache != null) cache.evict(r.getSlug());
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
