package com.itjobrecommendation.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

import com.itjobrecommendation.backend.entity.Account;
import com.itjobrecommendation.backend.entity.Job;
import com.itjobrecommendation.backend.entity.Source;
import com.itjobrecommendation.backend.entity.UserInteraction;
import com.itjobrecommendation.backend.entity.enums.SourceStatus;
import com.itjobrecommendation.backend.entity.enums.UserInteractionAction;
import com.itjobrecommendation.backend.entity.id.UserInteractionId;
import com.itjobrecommendation.backend.repository.DashboardRepository;

import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;

/**
 * Runs the real Hibernate/native SQL path against PostgreSQL, in a disposable schema.
 * Set DASHBOARD_TEST_JDBC_URL to a test database URL (including user/password if needed).
 */
@EnabledIfEnvironmentVariable(named = "DASHBOARD_TEST_JDBC_URL", matches = ".+")
class DashboardServiceTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2025-12-31T18:30:00Z"), ZoneOffset.UTC);
    private static final String[] STATUSES = { "crawled", "error", "pending", "duplicate", null };
    private static final List<OffsetDateTime> EVENTS = Arrays.asList(
            null,
            OffsetDateTime.parse("2025-01-31T23:59:59.999999+07:00"),
            OffsetDateTime.parse("2025-02-01T00:00:00+07:00"),
            OffsetDateTime.parse("2025-10-05T23:59:59.999999+07:00"),
            OffsetDateTime.parse("2025-10-06T00:00:00+07:00"),
            OffsetDateTime.parse("2025-12-02T23:59:59.999999+07:00"),
            OffsetDateTime.parse("2025-12-03T00:00:00+07:00"),
            OffsetDateTime.parse("2025-12-25T23:59:59.999999+07:00"),
            OffsetDateTime.parse("2025-12-26T00:00:00+07:00"),
            OffsetDateTime.parse("2025-12-28T16:59:59.999999Z"),
            OffsetDateTime.parse("2025-12-28T17:00:00Z"),
            OffsetDateTime.parse("2025-12-31T16:59:59.999999Z"),
            OffsetDateTime.parse("2025-12-31T17:00:00Z"),
            OffsetDateTime.parse("2026-01-01T00:01:00+07:00"),
            OffsetDateTime.parse("2026-01-02T00:00:00+07:00"),
            OffsetDateTime.parse("2026-02-01T00:00:00+07:00"));

    private static SessionFactory factory;
    private static String jdbcUrl;
    private static String schema;
    private EntityManager em;
    private DashboardService service;

    @BeforeAll
    static void createIsolatedSchema() throws Exception {
        jdbcUrl = System.getenv("DASHBOARD_TEST_JDBC_URL");
        schema = "dashboard_test_" + UUID.randomUUID().toString().replace("-", "");
        try (var connection = DriverManager.getConnection(jdbcUrl); var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
        }
        var configuration = new Configuration();
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
        for (var entity : scanner.findCandidateComponents("com.itjobrecommendation.backend.entity")) {
            configuration.addAnnotatedClass(Class.forName(entity.getBeanClassName()));
        }
        factory = configuration
                .setProperty("hibernate.connection.url", jdbcUrl + (jdbcUrl.contains("?") ? "&" : "?")
                        + "currentSchema=" + schema)
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .setProperty("hibernate.jdbc.time_zone", "UTC")
                .setProperty("hibernate.generate_statistics", "true")
                .buildSessionFactory();
    }

    @AfterAll
    static void dropIsolatedSchema() throws Exception {
        try {
            if (factory != null) factory.close();
        } finally {
            if (schema != null) {
                try (var connection = DriverManager.getConnection(jdbcUrl);
                        var statement = connection.createStatement()) {
                    statement.execute("DROP SCHEMA " + schema + " CASCADE");
                }
            }
        }
    }

    @BeforeEach
    void beginTransaction() {
        em = factory.createEntityManager();
        em.getTransaction().begin();
        // Deliberately different from both UTC and Vietnam to catch session-timezone dependence.
        em.createNativeQuery("SET LOCAL TIME ZONE 'America/Los_Angeles'").executeUpdate();
        var repository = new JpaRepositoryFactory(em).getRepository(DashboardRepository.class);
        service = new DashboardService(repository, CLOCK);
    }

    @AfterEach
    void rollback() {
        if (em != null) {
            if (em.getTransaction().isActive()) em.getTransaction().rollback();
            em.close();
        }
    }

    @ParameterizedTest
    @CsvSource({
            "7d,day,2025-12-26,7",
            "30d,day,2025-12-03,30",
            "90d,week,2025-10-06,13",
            "12m,month,2025-02-01,12"
    })
    void matchesOriginalCountingAcrossVietnamTimeBoundaries(
            String range, String interval, LocalDate firstDate, int bucketCount) {
        for (int i = 0; i < EVENTS.size(); i++) insertEvent(i, EVENTS.get(i));
        em.flush();

        var result = service.getDashboardStats(range);
        List<String> keys = IntStream.range(0, bucketCount).mapToObj(i -> {
            LocalDate date = switch (interval) {
                case "week" -> firstDate.plusWeeks(i);
                case "month" -> firstDate.plusMonths(i);
                default -> firstDate.plusDays(i);
            };
            return "month".equals(interval) ? YearMonth.from(date).toString() : date.toString();
        }).toList();

        assertThat(result.getRange()).isEqualTo(range);
        assertThat(result.getInterval()).isEqualTo(interval);
        assertThat(result.getTotalJobs()).isEqualTo(EVENTS.size());
        assertThat(result.getTotalSources()).isEqualTo(EVENTS.size());
        assertThat(result.getTotalAccounts()).isEqualTo(
                IntStream.range(0, EVENTS.size()).filter(i -> i % 3 != 0).count());
        assertThat(result.getTotalInteractions()).isEqualTo(EVENTS.size());
        assertThat(result.getJobPostingTrend()).extracting("key").containsExactlyElementsOf(keys);
        assertThat(result.getUserGrowth()).extracting("key").containsExactlyElementsOf(keys);
        assertThat(result.getCrawlerPerformance()).extracting("key").containsExactlyElementsOf(keys);
        assertThat(result.getUserEngagement()).extracting("key").containsExactlyElementsOf(keys);

        for (int i = 0; i < bucketCount; i++) {
            String key = keys.get(i);
            List<Integer> matching = IntStream.range(0, EVENTS.size())
                    .filter(index -> EVENTS.get(index) != null)
                    .filter(index -> !EVENTS.get(index).isBefore(firstDate.atStartOfDay(ZONE).toOffsetDateTime()))
                    .filter(index -> key.equals(originalBucketKey(EVENTS.get(index), interval)))
                    .boxed().toList();
            assertThat(result.getJobPostingTrend().get(i).getCount()).isEqualTo(matching.size());
            // Growth intentionally includes subsequently deleted accounts, as before.
            assertThat(result.getUserGrowth().get(i).getCount()).isEqualTo(matching.size());
            var source = result.getCrawlerPerformance().get(i);
            assertThat(source.getTotal()).isEqualTo(matching.size());
            assertThat(source.getCrawled()).isEqualTo(countStatus(matching, "crawled"));
            assertThat(source.getError()).isEqualTo(countStatus(matching, "error"));
            assertThat(source.getPending()).isEqualTo(countStatus(matching, "pending"));
            assertThat(source.getDuplicate()).isEqualTo(countStatus(matching, "duplicate"));
            var interaction = result.getUserEngagement().get(i);
            assertThat(interaction.getTotal()).isEqualTo(matching.size());
            assertThat(interaction.getInterest()).isEqualTo(matching.stream().filter(index -> index % 2 == 0).count());
            assertThat(interaction.getIgnore()).isEqualTo(matching.stream().filter(index -> index % 2 != 0).count());
        }
        assertThat(result.getJobPostingTrend().getLast().getLabel())
                .isEqualTo("month".equals(interval) ? "01/2026" : "week".equals(interval) ? "29/12" : "01/01");
    }

    @Test
    void returnsZeroFilledBucketsWhenDatabaseIsEmpty() {
        var result = service.getDashboardStats("7d");
        assertThat(result.getTotalJobs()).isZero();
        assertThat(result.getTotalSources()).isZero();
        assertThat(result.getTotalAccounts()).isZero();
        assertThat(result.getTotalInteractions()).isZero();
        assertThat(result.getJobPostingTrend()).hasSize(7).allSatisfy(point -> assertThat(point.getCount()).isZero());
        assertThat(result.getUserGrowth()).hasSize(7).allSatisfy(point -> assertThat(point.getCount()).isZero());
        assertThat(result.getCrawlerPerformance()).hasSize(7).allSatisfy(point -> {
            assertThat(point.getTotal()).isZero();
            assertThat(point.getCrawled()).isZero();
            assertThat(point.getError()).isZero();
            assertThat(point.getPending()).isZero();
            assertThat(point.getDuplicate()).isZero();
        });
        assertThat(result.getUserEngagement()).hasSize(7).allSatisfy(point -> {
            assertThat(point.getTotal()).isZero();
            assertThat(point.getInterest()).isZero();
            assertThat(point.getIgnore()).isZero();
        });
    }

    @Test
    void transfersOneAggregateRowPerChartForRepeatedEvents() {
        for (int i = 0; i < 100; i++) insertEvent(i, OffsetDateTime.now(CLOCK));
        em.flush();
        factory.getStatistics().clear();

        var result = service.getDashboardStats("7d");

        assertThat(result.getJobPostingTrend().getLast().getCount()).isEqualTo(100);
        assertThat(result.getUserGrowth().getLast().getCount()).isEqualTo(100);
        assertThat(result.getCrawlerPerformance().getLast().getTotal()).isEqualTo(100);
        assertThat(result.getUserEngagement().getLast().getTotal()).isEqualTo(100);
        var aggregateQueries = Arrays.stream(factory.getStatistics().getQueries())
                .filter(sql -> sql.contains("date_trunc")).toList();
        assertThat(aggregateQueries).hasSize(4).allSatisfy(sql -> assertThat(
                factory.getStatistics().getQueryStatistics(sql).getExecutionRowCount()).isEqualTo(1));
    }

    private void insertEvent(int index, OffsetDateTime timestamp) {
        var source = new Source();
        source.setCrawledAt(timestamp);
        String status = STATUSES[index % STATUSES.length];
        source.setStatus(status == null ? null : SourceStatus.valueOf(status));
        em.persist(source);
        var job = new Job();
        job.setPostedAt(timestamp);
        job.setSource(source);
        em.persist(job);
        var account = new Account();
        account.setCreatedAt(timestamp);
        account.setDeletedAt(index % 3 == 0 ? OffsetDateTime.now(CLOCK) : null);
        em.persist(account);
        var interaction = new UserInteraction();
        interaction.setId(new UserInteractionId(account.getId(), job.getId()));
        interaction.setAccount(account);
        interaction.setJob(job);
        interaction.setCreatedAt(timestamp);
        interaction.setAction(index % 2 == 0 ? UserInteractionAction.interest : UserInteractionAction.ignore);
        em.persist(interaction);
    }

    private long countStatus(List<Integer> matching, String status) {
        return matching.stream().filter(index -> status.equals(STATUSES[index % STATUSES.length])).count();
    }

    private String originalBucketKey(OffsetDateTime timestamp, String interval) {
        LocalDate date = timestamp.atZoneSameInstant(ZONE).toLocalDate();
        return switch (interval) {
            case "week" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString();
            case "month" -> YearMonth.from(date).toString();
            default -> date.toString();
        };
    }

}
