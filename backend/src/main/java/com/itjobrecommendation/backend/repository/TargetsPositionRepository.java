package com.itjobrecommendation.backend.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.entity.Profile;
import com.itjobrecommendation.backend.entity.TargetsPosition;
import com.itjobrecommendation.backend.entity.id.TargetsPositionId;

public interface TargetsPositionRepository extends JpaRepository<TargetsPosition, TargetsPositionId> {
    void deleteByProfile(Profile profile);

    @EntityGraph(attributePaths = "position")
    List<TargetsPosition> findByProfile(Profile profile);

    @Modifying
    @Query("DELETE FROM TargetsPosition r WHERE r.position.id = :id")
    void deleteByPositionId(@Param("id") UUID id);
}
