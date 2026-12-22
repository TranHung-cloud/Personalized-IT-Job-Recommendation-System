package com.itjobrecommendation.backend.service;

import com.itjobrecommendation.backend.dto.AdminCompanyDTO.*;
import com.itjobrecommendation.backend.dto.CompanyComparisonSnapshot;
import com.itjobrecommendation.backend.dto.CompanyComparisonSnapshot.Name;
import com.itjobrecommendation.backend.dto.CompanyComparisonSnapshot.Scored;
import com.itjobrecommendation.backend.repository.AdminCompanyRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AdminCompanyService {
    private static final Logger LOG = LoggerFactory.getLogger(AdminCompanyService.class);
    private final AdminCompanyRepository repository;
    private final MediaService media;
    private final CacheManager cacheManager;

    @Transactional(readOnly = true)
    public Page<CompanyView> list(String search, String comparison, UUID excludeId, Pageable pageable) {
        if (!Set.of("all", "similar", "none").contains(comparison))
            throw new IllegalArgumentException("Bộ lọc công ty tương tự không hợp lệ.");
        var companies = repository.summaries();
        var matches = comparisons(companies);
        var byId = byId(companies);
        String keyword = CompanyNameNormalizer.normalize(search);
        var filtered = companies.stream()
                .filter(c -> !c.id().equals(excludeId))
                .filter(c -> keyword.isBlank() || CompanyNameNormalizer.normalize(c.name()).contains(keyword)
                        || c.name().toLowerCase(java.util.Locale.ROOT)
                                .contains(search.trim().toLowerCase(java.util.Locale.ROOT)))
                .filter(c -> comparison.equals("all") || comparison.equals("similar") == !matches.get(c.id()).isEmpty())
                .toList();
        int from = (int) Math.min(pageable.getOffset(), filtered.size());
        int to = Math.min(from + pageable.getPageSize(), filtered.size());
        return new PageImpl<>(filtered.subList(from, to).stream()
                .map(c -> view(c, matches, byId, 1)).toList(), pageable, filtered.size());
    }

    @Transactional(readOnly = true)
    public CompanyView detail(UUID id) {
        var companies = repository.summaries();
        var byId = byId(companies);
        Summary company = byId.get(id);
        if (company == null)
            throw missing();
        return view(company, comparisons(companies), byId, Integer.MAX_VALUE);
    }

    @Transactional(readOnly = true)
    public Page<JobView> jobs(UUID id, String search, Pageable pageable) {
        requireExists(id);
        return new PageImpl<>(repository.jobs(id, pattern(search), pageable.getPageSize(), pageable.getOffset()),
                pageable, repository.jobCount(id, pattern(search)));
    }

    @Transactional(readOnly = true)
    public Page<Member> members(UUID id, String search, Pageable pageable) {
        requireExists(id);
        var members = new LinkedHashMap<UUID, Member>();
        for (var row : repository.memberRows(id, pattern(search), pageable.getPageSize(), pageable.getOffset())) {
            Member member = members.computeIfAbsent(row.getId(),
                    ignored -> new Member(row.getId(), row.getEmail(), new ArrayList<>()));
            member.experiences().add(new Experience(row.getPosition(), row.getStartAt(), row.getEndAt()));
        }
        return new PageImpl<>(List.copyOf(members.values()), pageable, repository.memberCount(id, pattern(search)));
    }

    @Transactional
    public void update(UUID id, String name, MultipartFile logo) {
        String trimmed = name == null ? "" : name.trim();
        String normalized = CompanyNameNormalizer.normalize(trimmed);
        if (trimmed.length() > 255 || normalized.isBlank())
            throw new IllegalArgumentException("Tên công ty phải có nội dung và không quá 255 ký tự.");
        if (repository.lock(List.of(id)).isEmpty())
            throw missing();
        String logoPath = repository.logoPath(id);
        if (logo != null && !logo.isEmpty()) {
            String uploaded = media.uploadCompanyLogo(logo);
            // A DB rollback must not leave the newly uploaded object behind.
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        try {
                            media.delete(uploaded);
                        } catch (RuntimeException ex) {
                            LOG.warn("Cannot clean up rolled-back company logo", ex);
                        }
                    }
                }
            });
            logoPath = uploaded;
        }
        repository.update(id, trimmed, normalized, logoPath);
    }

    @Transactional
    public void merge(UUID sourceId, UUID targetId) {
        if (sourceId.equals(targetId))
            throw new IllegalArgumentException("Hãy chọn một công ty khác để gộp.");
        // Lock both parents in database UUID order to prevent overlapping merges and FK
        // races.
        if (repository.lock(List.of(sourceId, targetId)).size() != 2)
            throw missing();
        repository.copyExperiences(sourceId, targetId);
        repository.deleteSourceExperiences(sourceId);
        repository.moveJobs(sourceId, targetId);
        repository.deleteCompany(sourceId);
    }

    private void requireExists(UUID id) {
        if (!repository.existsById(id))
            throw missing();
    }

    private static String pattern(String value) {
        return "%" + value.trim().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Công ty không còn tồn tại. Vui lòng tải lại danh sách.");
    }

    private static Map<UUID, Summary> byId(List<Summary> companies) {
        var result = new HashMap<UUID, Summary>();
        companies.forEach(c -> result.put(c.id(), c));
        return result;
    }

    private static CompanyView view(Summary company, Map<UUID, List<Scored>> matches,
            Map<UUID, Summary> byId, int previewSize) {
        var candidates = matches.get(company.id());
        var preview = candidates.stream().limit(previewSize).map(match -> {
            Summary other = byId.get(match.id());
            return new SimilarCompany(other.id(), other.name(), other.hasLogo(), other.jobCount(),
                    other.userCount(), match.score());
        }).toList();
        return new CompanyView(company.id(), company.name(), company.hasLogo(), company.jobCount(),
                company.userCount(), candidates.size(), preview);
    }

    private Map<UUID, List<Scored>> comparisons(List<Summary> companies) {
        var names = companies.stream().map(c -> new Name(c.id(), CompanyNameNormalizer.normalize(c.name()))).toList();
        Cache cache = cacheManager.getCache("company-comparison");
        CompanyComparisonSnapshot snapshot = cache == null ? null
                : cache.get("snapshot", CompanyComparisonSnapshot.class);
        if (snapshot != null && snapshot.names().equals(names))
            return snapshot.matches();
        return rebuildComparisons(names, cache);
    }

    private synchronized Map<UUID, List<Scored>> rebuildComparisons(List<Name> names, Cache cache) {
        CompanyComparisonSnapshot snapshot = cache == null ? null
                : cache.get("snapshot", CompanyComparisonSnapshot.class);
        if (snapshot != null && snapshot.names().equals(names))
            return snapshot.matches();
        Map<UUID, List<Scored>> matches = new LinkedHashMap<>();
        Map<String, List<Integer>> bigrams = new HashMap<>();
        for (int i = 0; i < names.size(); i++) {
            Name current = names.get(i);
            matches.put(current.id(), new ArrayList<>());
            if (current.normalized().isBlank())
                continue;
            Set<Integer> candidates = new HashSet<>();
            Set<String> keys = new HashSet<>();
            // Exact key also covers one-character brands. Bigrams narrow fuzzy comparisons.
            keys.add("exact:" + current.normalized());
            if (current.normalized().length() > 4) {
                for (int j = 0; j + 1 < current.normalized().length(); j++)
                    keys.add("gram:" + current.normalized().substring(j, j + 2));
            }
            for (String key : keys)
                candidates.addAll(bigrams.getOrDefault(key, List.of()));
            for (int previous : candidates) {
                Name other = names.get(previous);
                double score = CompanyComparison.score(current.normalized(), other.normalized());
                if (score >= .90) {
                    matches.get(current.id()).add(new Scored(other.id(), score));
                    matches.get(other.id()).add(new Scored(current.id(), score));
                }
            }
            for (String key : keys)
                bigrams.computeIfAbsent(key, ignored -> new ArrayList<>()).add(i);
        }
        matches.replaceAll((id, values) -> values.stream()
                .sorted(Comparator.comparingDouble(Scored::score).reversed().thenComparing(s -> s.id().toString()))
                .toList());
        var immutable = Map.copyOf(matches);
        if (cache != null) {
            cache.put("snapshot", new CompanyComparisonSnapshot(names, immutable));
        }
        return immutable;
    }
}
