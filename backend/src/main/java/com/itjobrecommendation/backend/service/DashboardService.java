package com.itjobrecommendation.backend.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.itjobrecommendation.backend.dto.CrawlerPerformancePointDTO;
import com.itjobrecommendation.backend.dto.DashboardStatsDTO;
import com.itjobrecommendation.backend.dto.TimeSeriesPointDTO;
import com.itjobrecommendation.backend.dto.UserEngagementPointDTO;
import com.itjobrecommendation.backend.repository.DashboardRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final DashboardRepository dashboardRepository;
    private final Clock clock;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY_LABEL_FORMAT = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter MONTH_LABEL_FORMAT = DateTimeFormatter.ofPattern("MM/yyyy");

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "dashboard", key = "#root.target.cacheKey(#p0)")
    public DashboardStatsDTO getDashboardStats(String rangeParam) {
        String range = normalizeRange(rangeParam);
        LocalDate today = LocalDate.now(clock.withZone(ZONE));

        OffsetDateTime startTime;
        String interval;

        // Initialize Buckets
        Map<String, BucketMeta> bucketMetaMap = new LinkedHashMap<>();

        if ("7d".equals(range)) {
            interval = "day";
            startTime = today.minusDays(6).atStartOfDay(ZONE).toOffsetDateTime();
            for (int i = 6; i >= 0; i--) {
                LocalDate date = today.minusDays(i);
                String key = date.toString();
                String label = date.format(DAY_LABEL_FORMAT);
                bucketMetaMap.put(key, new BucketMeta(key, label));
            }
        } else if ("30d".equals(range)) {
            interval = "day";
            startTime = today.minusDays(29).atStartOfDay(ZONE).toOffsetDateTime();
            for (int i = 29; i >= 0; i--) {
                LocalDate date = today.minusDays(i);
                String key = date.toString();
                String label = date.format(DAY_LABEL_FORMAT);
                bucketMetaMap.put(key, new BucketMeta(key, label));
            }
        } else if ("90d".equals(range)) {
            interval = "week";
            LocalDate mondayThisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            startTime = mondayThisWeek.minusWeeks(12).atStartOfDay(ZONE).toOffsetDateTime();
            for (int i = 12; i >= 0; i--) {
                LocalDate weekMonday = mondayThisWeek.minusWeeks(i);
                String key = weekMonday.toString();
                String label = weekMonday.format(DAY_LABEL_FORMAT);
                bucketMetaMap.put(key, new BucketMeta(key, label));
            }
        } else { // "12m"
            interval = "month";
            YearMonth currentMonth = YearMonth.from(today);
            startTime = currentMonth.minusMonths(11).atDay(1).atStartOfDay(ZONE).toOffsetDateTime();
            for (int i = 11; i >= 0; i--) {
                YearMonth ym = currentMonth.minusMonths(i);
                String key = ym.toString();
                String label = ym.format(MONTH_LABEL_FORMAT);
                bucketMetaMap.put(key, new BucketMeta(key, label));
            }
        }

        // Summary Totals
        long totalJobs = dashboardRepository.countJobs();
        long totalSources = dashboardRepository.countSources();
        long totalAccounts = dashboardRepository.countActiveAccounts();
        long totalInteractions = dashboardRepository.countInteractions();

        // 1. Job Posting Trend
        Map<String, Long> jobTrendCounts = new LinkedHashMap<>();
        for (String k : bucketMetaMap.keySet()) {
            jobTrendCounts.put(k, 0L);
        }
        var jobRows = dashboardRepository.countJobsByPeriod(interval, ZONE.getId(), startTime);

        for (var row : jobRows) {
            String key = row.getBucketKey();
            if (jobTrendCounts.containsKey(key)) {
                jobTrendCounts.put(key, row.getCount());
            }
        }

        List<TimeSeriesPointDTO> jobPostingTrend = new ArrayList<>();
        for (Map.Entry<String, Long> entry : jobTrendCounts.entrySet()) {
            BucketMeta meta = bucketMetaMap.get(entry.getKey());
            jobPostingTrend.add(TimeSeriesPointDTO.builder()
                    .key(entry.getKey())
                    .label(meta.label)
                    .count(entry.getValue())
                    .build());
        }

        // 2. Crawler Performance
        Map<String, CrawlerPerformancePointDTO> crawlerMap = new LinkedHashMap<>();
        for (Map.Entry<String, BucketMeta> entry : bucketMetaMap.entrySet()) {
            crawlerMap.put(entry.getKey(), CrawlerPerformancePointDTO.builder()
                    .key(entry.getKey())
                    .label(entry.getValue().label)
                    .total(0)
                    .crawled(0)
                    .error(0)
                    .pending(0)
                    .duplicate(0)
                    .build());
        }

        var sourceRows = dashboardRepository.countSourcesByPeriod(interval, ZONE.getId(), startTime);

        for (var row : sourceRows) {
            String key = row.getBucketKey();
            CrawlerPerformancePointDTO point = crawlerMap.get(key);
            if (point != null) {
                point.setTotal(row.getTotal());
                point.setCrawled(row.getCrawled());
                point.setError(row.getError());
                point.setPending(row.getPending());
                point.setDuplicate(row.getDuplicate());
            }
        }
        List<CrawlerPerformancePointDTO> crawlerPerformance = new ArrayList<>(crawlerMap.values());

        // 3. User Growth
        Map<String, Long> userGrowthCounts = new LinkedHashMap<>();
        for (String k : bucketMetaMap.keySet()) {
            userGrowthCounts.put(k, 0L);
        }
        var accountRows = dashboardRepository.countAccountsByPeriod(interval, ZONE.getId(), startTime);

        for (var row : accountRows) {
            String key = row.getBucketKey();
            if (userGrowthCounts.containsKey(key)) {
                userGrowthCounts.put(key, row.getCount());
            }
        }

        List<TimeSeriesPointDTO> userGrowth = new ArrayList<>();
        for (Map.Entry<String, Long> entry : userGrowthCounts.entrySet()) {
            BucketMeta meta = bucketMetaMap.get(entry.getKey());
            userGrowth.add(TimeSeriesPointDTO.builder()
                    .key(entry.getKey())
                    .label(meta.label)
                    .count(entry.getValue())
                    .build());
        }

        // 4. User Engagement
        Map<String, UserEngagementPointDTO> engagementMap = new LinkedHashMap<>();
        for (Map.Entry<String, BucketMeta> entry : bucketMetaMap.entrySet()) {
            engagementMap.put(entry.getKey(), UserEngagementPointDTO.builder()
                    .key(entry.getKey())
                    .label(entry.getValue().label)
                    .total(0)
                    .interest(0)
                    .ignore(0)
                    .build());
        }

        var interactionRows = dashboardRepository.countInteractionsByPeriod(interval, ZONE.getId(), startTime);

        for (var row : interactionRows) {
            String key = row.getBucketKey();
            UserEngagementPointDTO point = engagementMap.get(key);
            if (point != null) {
                point.setTotal(row.getTotal());
                point.setInterest(row.getInterest());
                point.setIgnore(row.getIgnore());
            }
        }
        List<UserEngagementPointDTO> userEngagement = new ArrayList<>(engagementMap.values());

        return DashboardStatsDTO.builder()
                .range(range)
                .interval(interval)
                .totalJobs(totalJobs)
                .totalSources(totalSources)
                .totalAccounts(totalAccounts)
                .totalInteractions(totalInteractions)
                .jobPostingTrend(jobPostingTrend)
                .crawlerPerformance(crawlerPerformance)
                .userGrowth(userGrowth)
                .userEngagement(userEngagement)
                .build();
    }

    // Bucket dates change at midnight in Vietnam, even when an entry still has TTL.
    public String cacheKey(String rangeParam) {
        return normalizeRange(rangeParam) + ":" + LocalDate.now(clock.withZone(ZONE));
    }

    private String normalizeRange(String range) {
        if (range == null) return "30d";
        String lower = range.trim().toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "7d", "7days", "week" -> "7d";
            case "90d", "90days", "quarter" -> "90d";
            case "12m", "1y", "year" -> "12m";
            default -> "30d";
        };
    }

    private static class BucketMeta {
        final String key;
        final String label;

        BucketMeta(String key, String label) {
            this.key = key;
            this.label = label;
        }
    }
}
