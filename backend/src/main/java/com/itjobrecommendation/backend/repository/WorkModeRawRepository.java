package com.itjobrecommendation.backend.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.entity.WorkModeRaw;

public interface WorkModeRawRepository
        extends JpaRepository<WorkModeRaw, String>, JpaSpecificationExecutor<WorkModeRaw> {
    Optional<WorkModeRaw> findByRawName(String rawName);

    @Query("SELECT r.rawName FROM WorkModeRaw r WHERE r.canonical.id = :id")
    List<String> findRawNamesByCanonicalId(@Param("id") UUID id);

    @Query("""
            SELECT r.canonical.id, COUNT(r.rawName) FROM WorkModeRaw r
            WHERE r.canonical.id IN :ids GROUP BY r.canonical.id
            """)
    List<Object[]> countByCanonicalIds(@Param("ids") List<UUID> ids);

    @Modifying
    @Query("DELETE FROM WorkModeRaw r WHERE r.rawName IN :rawNames")
    void deleteByRawNames(@Param("rawNames") List<String> rawNames);
}
