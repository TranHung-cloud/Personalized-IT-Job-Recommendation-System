package com.itjobrecommendation.backend.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.entity.PrefersWorkMode;
import com.itjobrecommendation.backend.entity.Profile;
import com.itjobrecommendation.backend.entity.id.PrefersWorkModeId;

public interface PrefersWorkModeRepository extends JpaRepository<PrefersWorkMode, PrefersWorkModeId> {
    void deleteByProfile(Profile profile);

    @EntityGraph(attributePaths = "workMode")
    List<PrefersWorkMode> findByProfile(Profile profile);

    @Modifying
    @Query("DELETE FROM PrefersWorkMode r WHERE r.workMode.id = :id")
    void deleteByWorkModeId(@Param("id") UUID id);
}
