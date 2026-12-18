package dev.forkful.restaurant;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MenuItemRepository extends JpaRepository<MenuItem, UUID> {
    List<MenuItem> findByRestaurantIdOrderByPositionAscNameAsc(UUID restaurantId);

    List<MenuItem> findByIdIn(Collection<UUID> ids);
}
