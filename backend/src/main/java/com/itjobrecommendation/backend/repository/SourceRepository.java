package com.itjobrecommendation.backend.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.entity.PositionRaw;
import com.itjobrecommendation.backend.entity.Source;
import com.itjobrecommendation.backend.entity.WorkModeRaw;

public interface SourceRepository extends JpaRepository<Source, UUID> {
    List<Source> findByPositionRaw(PositionRaw positionRaw);

    List<Source> findByWorkModeRaw(WorkModeRaw workModeRaw);

    @Modifying
    @Query("UPDATE Source s SET s.positionRaw = null WHERE s.positionRaw.rawName IN :rawNames")
    void clearPositionRawByRawNames(@Param("rawNames") List<String> rawNames);

    @Modifying
    @Query("UPDATE Source s SET s.workModeRaw = null WHERE s.workModeRaw.rawName IN :rawNames")
    void clearWorkModeRawByRawNames(@Param("rawNames") List<String> rawNames);
}
