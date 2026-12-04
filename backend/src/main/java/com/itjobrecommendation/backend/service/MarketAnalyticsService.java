package com.itjobrecommendation.backend.service;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.itjobrecommendation.backend.dto.MarketAnalyticsDTO;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MarketAnalyticsService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public MarketAnalyticsDTO getAnalytics(String requestedRange, int requestedTopN, List<UUID> requestedLocationIds) {
        String range = normalizeRange(requestedRange);
        int topN = normalizeTopN(requestedTopN);
        OffsetDateTime end = OffsetDateTime.now(ZONE);
        OffsetDateTime start = switch (range) {
            case "30d" -> end.minusDays(30);
            case "90d" -> end.minusDays(90);
            case "2y" -> end.minusYears(2);
            case "3y" -> end.minusYears(3);
            default -> end.minusYears(1);
        };
        List<UUID> locationIds = requestedLocationIds == null ? List.of() : requestedLocationIds.stream()
                .filter(id -> id != null).distinct().toList();

        String locationFilter = locationFilter("j", locationIds, "selectedLocation");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("start", start);
        params.put("end", end);
        addLocationParams(params, "selectedLocation", locationIds);

        List<Object[]> positionRows = query("""
                SELECT p.pos_name, COUNT(DISTINCT j.job_id) AS job_count
                FROM job j JOIN position p ON p.pos_id = j.pos_id
                WHERE j.job_posted_at >= :start AND j.job_posted_at <= :end
                """ + locationFilter + " GROUP BY p.pos_id, p.pos_name ORDER BY job_count DESC, p.pos_name LIMIT " + topN,
                params);
        List<MarketAnalyticsDTO.PositionCount> topPositions = positionRows.stream()
                .map(row -> new MarketAnalyticsDTO.PositionCount((String) row[0], ((Number) row[1]).longValue()))
                .toList();
        List<String> positionNames = topPositions.stream().map(MarketAnalyticsDTO.PositionCount::position).toList();

        List<MarketAnalyticsDTO.SalaryByPosition> salaries = salaryRows(positionNames, locationIds, start, end);
        List<MarketAnalyticsDTO.SkillRate> skillRates = skillRates(positionNames, locationIds, start, end);
        List<String> topSkills = skillRates.stream().map(MarketAnalyticsDTO.SkillRate::skill).distinct().toList();
        List<MarketAnalyticsDTO.LocationCount> locations = topLocations(topN, locationIds, start, end);

        return new MarketAnalyticsDTO(range, topN, topPositions, salaries, topSkills, skillRates, locations);
    }

    private List<MarketAnalyticsDTO.SalaryByPosition> salaryRows(
            List<String> positions, List<UUID> locationIds, OffsetDateTime start, OffsetDateTime end) {
        if (positions.isEmpty()) return List.of();
        Map<String, Object> params = baseParams(start, end, locationIds);
        addStringParams(params, "salaryPosition", positions);
        String locationFilter = locationFilter("j", locationIds, "salaryLocation");
        params.putAll(locationOnlyParams("salaryLocation", locationIds));
        List<Object[]> rows = query("""
                SELECT p.pos_name, j.job_exp_min, j.job_sal_min, j.job_sal_max
                FROM job j JOIN position p ON p.pos_id = j.pos_id
                WHERE j.job_posted_at >= :start AND j.job_posted_at <= :end
                  AND p.pos_name IN (%s)
                  AND j.job_exp_min IS NOT NULL
                  AND (j.job_sal_min IS NOT NULL OR j.job_sal_max IS NOT NULL)
                """.formatted(placeholders("salaryPosition", positions.size())) + locationFilter,
                params);

        Map<String, List<Double>> values = new HashMap<>();
        for (Object[] row : rows) {
            String position = (String) row[0];
            int years = ((Number) row[1]).intValue();
            Double salaryMin = row[2] == null ? null : ((Number) row[2]).doubleValue();
            Double salaryMax = row[3] == null ? null : ((Number) row[3]).doubleValue();
            Double salary = salaryMin != null && salaryMax != null ? (salaryMin + salaryMax) / 2
                    : salaryMin != null ? salaryMin : salaryMax;
            values.computeIfAbsent(position + "|" + experienceLevel(years), ignored -> new ArrayList<>()).add(salary);
        }

        return positions.stream().map(position -> new MarketAnalyticsDTO.SalaryByPosition(
                position,
                median(values.get(position + "|Fresher")),
                median(values.get(position + "|Junior")),
                median(values.get(position + "|Middle")),
                median(values.get(position + "|Senior")))).toList();
    }

    private List<MarketAnalyticsDTO.SkillRate> skillRates(
            List<String> positions, List<UUID> locationIds, OffsetDateTime start, OffsetDateTime end) {
        if (positions.isEmpty()) return List.of();
        Map<String, Object> params = baseParams(start, end, locationIds);
        addStringParams(params, "ratePosition", positions);
        params.putAll(locationOnlyParams("rateLocation", locationIds));
        String locationFilter = locationFilter("j", locationIds, "rateLocation");
        List<Object[]> denominatorRows = query("""
                SELECT p.pos_name, COUNT(DISTINCT j.job_id)
                FROM job j JOIN position p ON p.pos_id = j.pos_id
                WHERE j.job_posted_at >= :start AND j.job_posted_at <= :end
                  AND p.pos_name IN (%s)
                """.formatted(placeholders("ratePosition", positions.size())) + locationFilter
                + " GROUP BY p.pos_name", params);
        Map<String, Long> denominators = denominatorRows.stream().collect(Collectors.toMap(
                row -> (String) row[0], row -> ((Number) row[1]).longValue()));

        Map<String, Object> numeratorParams = baseParams(start, end, locationIds);
        addStringParams(numeratorParams, "numPosition", positions);
        addLocationParams(numeratorParams, "numLocation", locationIds);
        List<Object[]> numeratorRows = query("""
                SELECT p.pos_name, s.sk_name, COUNT(DISTINCT j.job_id)
                FROM job j JOIN position p ON p.pos_id = j.pos_id
                JOIN job_skill js ON js.job_id = j.job_id JOIN skill s ON s.sk_id = js.sk_id
                WHERE j.job_posted_at >= :start AND j.job_posted_at <= :end
                  AND p.pos_name IN (%s)
                """.formatted(placeholders("numPosition", positions.size()))
                + locationFilter("j", locationIds, "numLocation")
                + " GROUP BY p.pos_name, s.sk_name", numeratorParams);

        List<MarketAnalyticsDTO.SkillRate> result = new ArrayList<>();
        for (String position : positions) {
            long denominator = denominators.getOrDefault(position, 0L);
            List<Object[]> positionSkills = numeratorRows.stream()
                    .filter(row -> position.equals(row[0]))
                    .sorted(Comparator.comparingLong((Object[] row) -> ((Number) row[2]).longValue())
                            .reversed().thenComparing(row -> (String) row[1]))
                    .limit(3)
                    .toList();
            for (Object[] row : positionSkills) {
                long numerator = ((Number) row[2]).longValue();
                double percentage = denominator == 0 ? 0 : 100.0 * numerator / denominator;
                result.add(new MarketAnalyticsDTO.SkillRate(
                        position, (String) row[1], numerator, denominator, percentage));
            }
        }
        return result;
    }

    private List<MarketAnalyticsDTO.LocationCount> topLocations(
            int topN, List<UUID> locationIds, OffsetDateTime start, OffsetDateTime end) {
        Map<String, Object> params = baseParams(start, end, locationIds);
        params.putAll(locationOnlyParams("chartLocation", locationIds));
        List<Object[]> rows = query("""
                SELECT l.loc_name, COUNT(DISTINCT j.job_id) AS job_count
                FROM job j JOIN job_location jl ON jl.job_id = j.job_id
                JOIN location l ON l.loc_id = jl.loc_id
                WHERE j.job_posted_at >= :start AND j.job_posted_at <= :end
                """ + (locationIds.isEmpty() ? "" : " AND l.loc_id IN (" + placeholders("chartLocation", locationIds.size()) + ")")
                        + " GROUP BY l.loc_id, l.loc_name ORDER BY job_count DESC, l.loc_name LIMIT " + topN,
                params);
        return rows.stream().map(row -> new MarketAnalyticsDTO.LocationCount(
                (String) row[0], ((Number) row[1]).longValue())).toList();
    }

    private List<Object[]> query(String sql, Map<String, Object> params) {
        Query query = entityManager.createNativeQuery(sql);
        params.forEach(query::setParameter);
        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        return rows;
    }

    private Map<String, Object> baseParams(OffsetDateTime start, OffsetDateTime end, List<UUID> locationIds) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("start", start);
        params.put("end", end);
        return params;
    }

    private String locationFilter(String jobAlias, List<UUID> ids, String parameterPrefix) {
        if (ids.isEmpty()) return "";
        return " AND EXISTS (SELECT 1 FROM job_location filter_jl WHERE filter_jl.job_id = " + jobAlias
                + ".job_id AND filter_jl.loc_id IN (" + placeholders(parameterPrefix, ids.size()) + "))";
    }

    private Map<String, Object> locationOnlyParams(String prefix, List<UUID> ids) {
        Map<String, Object> params = new LinkedHashMap<>();
        addLocationParams(params, prefix, ids);
        return params;
    }

    private void addLocationParams(Map<String, Object> params, String prefix, List<UUID> ids) {
        for (int i = 0; i < ids.size(); i++) params.put(prefix + i, ids.get(i));
    }

    private void addStringParams(Map<String, Object> params, String prefix, List<String> values) {
        for (int i = 0; i < values.size(); i++) params.put(prefix + i, values.get(i));
    }

    private String placeholders(String prefix, int count) {
        return java.util.stream.IntStream.range(0, count).mapToObj(i -> ":" + prefix + i)
                .collect(Collectors.joining(", "));
    }

    private String experienceLevel(int years) {
        if (years <= 0) return "Fresher";
        if (years <= 2) return "Junior";
        if (years <= 4) return "Middle";
        return "Senior";
    }

    private Double median(List<Double> values) {
        if (values == null || values.isEmpty()) return null;
        List<Double> sorted = values.stream().sorted(Comparator.naturalOrder()).toList();
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 0 ? (sorted.get(middle - 1) + sorted.get(middle)) / 2 : sorted.get(middle);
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
