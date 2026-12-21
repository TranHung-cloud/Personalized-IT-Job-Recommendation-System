package com.itjobrecommendation.backend.service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.itjobrecommendation.backend.dto.MarketAnalyticsDTO;
import com.itjobrecommendation.backend.repository.MarketAnalyticsRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MarketAnalyticsService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final MarketAnalyticsRepository marketAnalyticsRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "market-analytics", key = "#root.target.cacheKey(#p0, #p1, #p2)")
    public MarketAnalyticsDTO getAnalytics(String requestedRange, int requestedTopN, List<UUID> requestedLocationIds) {
        String range = normalizeRange(requestedRange);
        int topN = normalizeTopN(requestedTopN);
        OffsetDateTime end = OffsetDateTime.now(clock.withZone(ZONE));
        OffsetDateTime start = switch (range) {
            case "30d" -> end.minusDays(30);
            case "90d" -> end.minusDays(90);
            case "2y" -> end.minusYears(2);
            case "3y" -> end.minusYears(3);
            default -> end.minusYears(1);
        };
        List<UUID> locationIds = normalizeLocationIds(requestedLocationIds);

        var positions = marketAnalyticsRepository.findTopPositions(start, end, locationIds.isEmpty(), locationIds, topN);
        List<MarketAnalyticsDTO.PositionCount> topPositions = positions.stream()
                .map(row -> new MarketAnalyticsDTO.PositionCount(row.getPosition(), row.getJobCount()))
                .toList();
        List<MarketAnalyticsDTO.SalaryByPosition> salaries = salaryRows(positions, locationIds, start, end);
        List<MarketAnalyticsDTO.SkillRate> skillRates = skillRates(positions, locationIds, start, end);
        List<String> topSkills = skillRates.stream().map(MarketAnalyticsDTO.SkillRate::skill).distinct().toList();
        List<MarketAnalyticsDTO.LocationCount> locations = marketAnalyticsRepository
                .findTopLocations(start, end, locationIds.isEmpty(), locationIds, topN).stream()
                .map(row -> new MarketAnalyticsDTO.LocationCount(row.getLocation(), row.getJobCount()))
                .toList();

        return new MarketAnalyticsDTO(range, topN, topPositions, salaries, topSkills, skillRates, locations);
    }

    private List<MarketAnalyticsDTO.SalaryByPosition> salaryRows(
            List<MarketAnalyticsRepository.PositionCount> positions, List<UUID> locationIds,
            OffsetDateTime start, OffsetDateTime end) {
        if (positions.isEmpty()) return List.of();
        List<UUID> positionIds = positions.stream().map(MarketAnalyticsRepository.PositionCount::getPositionId).toList();
        Map<UUID, MarketAnalyticsRepository.SalaryMedian> medians = marketAnalyticsRepository
                .findSalaryMedians(positionIds, start, end, locationIds.isEmpty(), locationIds).stream()
                .collect(Collectors.toMap(MarketAnalyticsRepository.SalaryMedian::getPositionId, row -> row));
        return positions.stream().map(position -> {
            var median = medians.get(position.getPositionId());
            return new MarketAnalyticsDTO.SalaryByPosition(
                    position.getPosition(),
                    median == null ? null : median.getFresher(),
                    median == null ? null : median.getJunior(),
                    median == null ? null : median.getMiddle(),
                    median == null ? null : median.getSenior());
        }).toList();
    }

    private List<MarketAnalyticsDTO.SkillRate> skillRates(
            List<MarketAnalyticsRepository.PositionCount> positions, List<UUID> locationIds,
            OffsetDateTime start, OffsetDateTime end) {
        if (positions.isEmpty()) return List.of();
        List<UUID> positionIds = positions.stream().map(MarketAnalyticsRepository.PositionCount::getPositionId).toList();
        Map<UUID, List<MarketAnalyticsRepository.SkillCount>> skillsByPosition = marketAnalyticsRepository
                .countSkillsByPosition(positionIds, start, end, locationIds.isEmpty(), locationIds).stream()
                .collect(Collectors.groupingBy(MarketAnalyticsRepository.SkillCount::getPositionId));
        List<MarketAnalyticsDTO.SkillRate> result = new ArrayList<>();
        for (var position : positions) {
            long denominator = position.getJobCount();
            var topSkills = skillsByPosition.getOrDefault(position.getPositionId(), List.of()).stream()
                    .sorted(Comparator.comparingLong(MarketAnalyticsRepository.SkillCount::getJobCount)
                            .reversed().thenComparing(MarketAnalyticsRepository.SkillCount::getSkill))
                    .limit(3)
                    .toList();
            for (var skill : topSkills) {
                long numerator = skill.getJobCount();
                double percentage = denominator == 0 ? 0 : 100.0 * numerator / denominator;
                result.add(new MarketAnalyticsDTO.SkillRate(
                        position.getPosition(), skill.getSkill(), numerator, denominator, percentage));
            }
        }
        return result;
    }

    // Called by Spring's cache expression before the service method executes.
    public String cacheKey(String requestedRange, int requestedTopN, List<UUID> requestedLocationIds) {
        List<UUID> locationIds = normalizeLocationIds(requestedLocationIds);
        String locations = locationIds.isEmpty() ? "all" : locationIds.stream()
                .map(UUID::toString).collect(Collectors.joining(","));
        return normalizeRange(requestedRange) + ":top" + normalizeTopN(requestedTopN) + ":locations=" + locations;
    }

    private List<UUID> normalizeLocationIds(List<UUID> locationIds) {
        return locationIds == null ? List.of() : locationIds.stream()
                .filter(Objects::nonNull).distinct().sorted().toList();
    }

    private String normalizeRange(String range) {
        return switch (range == null ? "" : range) {
            case "30d", "90d", "2y", "3y" -> range;
            default -> "1y";
        };
    }

    private int normalizeTopN(int topN) {
        return topN == 5 || topN == 20 ? topN : 10;
    }
}
