package com.itjobrecommendation.backend.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.dto.OptionViewDTO;
import com.itjobrecommendation.backend.entity.Location;

public interface LocationRepository extends JpaRepository<Location, UUID> {
    @Query("""
            SELECT new com.itjobrecommendation.backend.dto.OptionViewDTO(e.id, e.name)
            FROM Location e
            WHERE :search IS NULL OR LOWER(e.name) LIKE :search
            ORDER BY e.name ASC
            """)
    Page<OptionViewDTO> findCanonicalItems(@Param("search") String search, Pageable pageable);

    @Query("""
            SELECT COUNT(e) > 0 FROM Location e
            WHERE LOWER(e.name) = LOWER(:name)
              AND (:excludeId IS NULL OR e.id <> :excludeId)
            """)
    boolean existsCanonicalName(@Param("name") String name, @Param("excludeId") UUID excludeId);

    @Modifying
    @Query("DELETE FROM Location e WHERE e.id = :id")
    void deleteCanonicalById(@Param("id") UUID id);
}
