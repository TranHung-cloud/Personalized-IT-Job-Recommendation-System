package com.itjobrecommendation.backend.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.entity.Profile;
import com.itjobrecommendation.backend.entity.TargetsLocation;
import com.itjobrecommendation.backend.entity.id.TargetsLocationId;

public interface TargetsLocationRepository extends JpaRepository<TargetsLocation, TargetsLocationId> {
    void deleteByProfile(Profile profile);

    @EntityGraph(attributePaths = "location")
    List<TargetsLocation> findByProfile(Profile profile);

    @Modifying
    @Query("DELETE FROM TargetsLocation r WHERE r.location.id = :id")
    void deleteByLocationId(@Param("id") UUID id);
}
