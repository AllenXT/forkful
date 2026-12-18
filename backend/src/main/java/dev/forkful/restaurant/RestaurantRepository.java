package dev.forkful.restaurant;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RestaurantRepository extends JpaRepository<Restaurant, UUID>, JpaSpecificationExecutor<Restaurant> {
    Optional<Restaurant> findBySlug(String slug);

    List<Restaurant> findByOwnerIdOrderByName(UUID ownerId);

    boolean existsByIdAndOwnerId(UUID id, UUID ownerId);

    @Query("select distinct r.cuisine from Restaurant r order by r.cuisine")
    List<String> findCuisines();

    /** Atomic increment: concurrent reviews cannot lose an update. */
    @Modifying
    @Query("update Restaurant r set r.ratingSum = r.ratingSum + :rating, r.ratingCount = r.ratingCount + 1 where r.id = :id")
    void addRating(UUID id, int rating);
}
