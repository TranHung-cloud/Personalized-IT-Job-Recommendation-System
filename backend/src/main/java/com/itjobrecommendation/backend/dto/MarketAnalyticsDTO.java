package com.itjobrecommendation.backend.dto;

import java.util.List;

public record MarketAnalyticsDTO(
        String range,
        int topN,
        List<PositionCount> topPositions,
        List<SalaryByPosition> salaryByPosition,
        List<String> skills,
        List<SkillRate> skillDistribution,
        List<LocationCount> topLocations) {

    public record PositionCount(String position, long count) {}

    public record SalaryByPosition(
            String position,
            Double fresher,
            Double junior,
            Double middle,
            Double senior) {}

    public record SkillRate(
            String position,
            String skill,
            long jobCount,
            long positionJobCount,
            double percentage) {}

    public record LocationCount(String location, long count) {}
}
