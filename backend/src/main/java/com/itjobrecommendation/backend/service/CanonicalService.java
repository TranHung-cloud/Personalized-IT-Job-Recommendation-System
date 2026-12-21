package com.itjobrecommendation.backend.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.itjobrecommendation.backend.dto.CanonicalItemViewDTO;
import com.itjobrecommendation.backend.dto.CanonicalUpdateRequestDTO;
import com.itjobrecommendation.backend.dto.OptionViewDTO;
import com.itjobrecommendation.backend.entity.Location;
import com.itjobrecommendation.backend.entity.Position;
import com.itjobrecommendation.backend.entity.Skill;
import com.itjobrecommendation.backend.entity.WorkMode;
import com.itjobrecommendation.backend.repository.JobLocationRepository;
import com.itjobrecommendation.backend.repository.JobRepository;
import com.itjobrecommendation.backend.repository.JobSkillRepository;
import com.itjobrecommendation.backend.repository.KnowsSkillRepository;
import com.itjobrecommendation.backend.repository.LocationRawRepository;
import com.itjobrecommendation.backend.repository.LocationRepository;
import com.itjobrecommendation.backend.repository.PositionRawRepository;
import com.itjobrecommendation.backend.repository.PositionRepository;
import com.itjobrecommendation.backend.repository.PrefersWorkModeRepository;
import com.itjobrecommendation.backend.repository.SkillRawRepository;
import com.itjobrecommendation.backend.repository.SkillRepository;
import com.itjobrecommendation.backend.repository.SourceLocationRawRepository;
import com.itjobrecommendation.backend.repository.SourceRepository;
import com.itjobrecommendation.backend.repository.SourceSkillRawRepository;
import com.itjobrecommendation.backend.repository.TargetsLocationRepository;
import com.itjobrecommendation.backend.repository.TargetsPositionRepository;
import com.itjobrecommendation.backend.repository.WorkModeRawRepository;
import com.itjobrecommendation.backend.repository.WorkModeRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CanonicalService {

    private final SkillRepository skillRepository;
    private final PositionRepository positionRepository;
    private final LocationRepository locationRepository;
    private final WorkModeRepository workModeRepository;
    private final SkillRawRepository skillRawRepository;
    private final PositionRawRepository positionRawRepository;
    private final LocationRawRepository locationRawRepository;
    private final WorkModeRawRepository workModeRawRepository;
    private final JobRepository jobRepository;
    private final SourceRepository sourceRepository;
    private final JobSkillRepository jobSkillRepository;
    private final JobLocationRepository jobLocationRepository;
    private final KnowsSkillRepository knowsSkillRepository;
    private final TargetsPositionRepository targetsPositionRepository;
    private final TargetsLocationRepository targetsLocationRepository;
    private final PrefersWorkModeRepository prefersWorkModeRepository;
    private final SourceSkillRawRepository sourceSkillRawRepository;
    private final SourceLocationRawRepository sourceLocationRawRepository;
    private final CacheManager cacheManager;

    @Transactional(readOnly = true)
    public Page<CanonicalItemViewDTO> getCanonicalItems(String type, String search, Pageable pageable) {
        String normalizedType = normalizeType(type);
        String searchPattern = (search != null && !search.isBlank())
                ? "%" + search.trim().toLowerCase(Locale.ROOT) + "%"
                : null;

        // Canonical lists always use name ordering, regardless of caller-provided sorting.
        Pageable nameOrderedPage = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        Page<OptionViewDTO> page = switch (normalizedType) {
            case "position" -> positionRepository.findCanonicalItems(searchPattern, nameOrderedPage);
            case "location" -> locationRepository.findCanonicalItems(searchPattern, nameOrderedPage);
            case "work-mode" -> workModeRepository.findCanonicalItems(searchPattern, nameOrderedPage);
            default -> skillRepository.findCanonicalItems(searchPattern, nameOrderedPage);
        };
        List<UUID> ids = new ArrayList<>();
        List<CanonicalItemViewDTO> items = new ArrayList<>();

        for (OptionViewDTO row : page.getContent()) {
            UUID id = row.getId();
            String name = row.getName();
            ids.add(id);
            items.add(CanonicalItemViewDTO.builder()
                    .id(id)
                    .name(name)
                    .type(normalizedType)
                    .jobCount(0)
                    .rawCount(0)
                    .build());
        }

        if (!ids.isEmpty()) {
            Map<UUID, Long> jobCounts = getJobCounts(normalizedType, ids);
            Map<UUID, Long> rawCounts = getRawCounts(normalizedType, ids);

            for (CanonicalItemViewDTO item : items) {
                item.setJobCount(jobCounts.getOrDefault(item.getId(), 0L));
                item.setRawCount(rawCounts.getOrDefault(item.getId(), 0L));
            }
        }

        return new PageImpl<>(items, pageable, page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public boolean isDuplicate(String type, String name, UUID excludeId) {
        String normalizedType = normalizeType(type);
        if (name == null || name.isBlank()) {
            return false;
        }

        String trimmedName = name.trim();
        return switch (normalizedType) {
            case "position" -> positionRepository.existsCanonicalName(trimmedName, excludeId);
            case "location" -> locationRepository.existsCanonicalName(trimmedName, excludeId);
            case "work-mode" -> workModeRepository.existsCanonicalName(trimmedName, excludeId);
            default -> skillRepository.existsCanonicalName(trimmedName, excludeId);
        };
    }

    @Transactional
    public CanonicalItemViewDTO createCanonical(CanonicalUpdateRequestDTO request) {
        String normTarget = normalizeType(request.getTargetType());
        String newName = request.getName().trim();

        if (newName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tên danh mục không được để trống");
        }

        if (isDuplicate(normTarget, newName, null)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Tên danh mục '" + newName + "' đã tồn tại trong danh mục này");
        }

        UUID newId = null;
        if ("skill".equals(normTarget)) {
            Skill skill = new Skill();
            skill.setName(newName);
            newId = skillRepository.save(skill).getId();
        } else if ("position".equals(normTarget)) {
            Position position = new Position();
            position.setName(newName);
            newId = positionRepository.save(position).getId();
        } else if ("location".equals(normTarget)) {
            Location location = new Location();
            location.setName(newName);
            newId = locationRepository.save(location).getId();
        } else if ("work-mode".equals(normTarget)) {
            WorkMode workMode = new WorkMode();
            workMode.setName(newName);
            newId = workModeRepository.save(workMode).getId();
        }

        evictOptions(normTarget);

        return CanonicalItemViewDTO.builder()
                .id(newId)
                .name(newName)
                .type(normTarget)
                .jobCount(0)
                .rawCount(0)
                .build();
    }

    @Transactional
    public void deleteCanonical(String type, UUID id) {
        String normalizedType = normalizeType(type);

        if ("skill".equals(normalizedType)) {
            List<String> rawNames = skillRawRepository.findRawNamesByCanonicalId(id);
            if (!rawNames.isEmpty()) {
                sourceSkillRawRepository.deleteByRawNames(rawNames);
                skillRawRepository.deleteByRawNames(rawNames);
            }
            jobSkillRepository.deleteBySkillId(id);
            knowsSkillRepository.deleteBySkillId(id);
            skillRepository.deleteCanonicalById(id);
        } else if ("position".equals(normalizedType)) {
            List<String> rawNames = positionRawRepository.findRawNamesByCanonicalId(id);
            if (!rawNames.isEmpty()) {
                sourceRepository.clearPositionRawByRawNames(rawNames);
                positionRawRepository.deleteByRawNames(rawNames);
            }
            jobRepository.clearPositionById(id);
            targetsPositionRepository.deleteByPositionId(id);
            positionRepository.deleteCanonicalById(id);
        } else if ("location".equals(normalizedType)) {
            List<String> rawNames = locationRawRepository.findRawNamesByCanonicalId(id);
            if (!rawNames.isEmpty()) {
                sourceLocationRawRepository.deleteByRawNames(rawNames);
                locationRawRepository.deleteByRawNames(rawNames);
            }
            jobLocationRepository.deleteByLocationId(id);
            targetsLocationRepository.deleteByLocationId(id);
            locationRepository.deleteCanonicalById(id);
        } else if ("work-mode".equals(normalizedType)) {
            List<String> rawNames = workModeRawRepository.findRawNamesByCanonicalId(id);
            if (!rawNames.isEmpty()) {
                sourceRepository.clearWorkModeRawByRawNames(rawNames);
                workModeRawRepository.deleteByRawNames(rawNames);
            }
            jobRepository.clearWorkModeById(id);
            prefersWorkModeRepository.deleteByWorkModeId(id);
            workModeRepository.deleteCanonicalById(id);
        }

        evictOptions(normalizedType);
    }

    private void evictOptions(String normalizedType) {
        String key = switch (normalizedType) {
            case "position" -> "positions";
            case "location" -> "locations";
            case "work-mode" -> "work-modes";
            default -> "skills";
        };
        Cache options = cacheManager.getCache("options");
        if (options != null) {
            // The transaction-aware cache defers eviction until the DB commit succeeds.
            options.evict(key);
        }
    }

    private Map<UUID, Long> getJobCounts(String normalizedType, List<UUID> ids) {
        List<Object[]> counts = switch (normalizedType) {
            case "position" -> jobRepository.countJobsByPositionIds(ids);
            case "location" -> jobLocationRepository.countJobsByLocationIds(ids);
            case "work-mode" -> jobRepository.countJobsByWorkModeIds(ids);
            default -> jobSkillRepository.countJobsBySkillIds(ids);
        };
        return toCountMap(counts);
    }

    private Map<UUID, Long> getRawCounts(String normalizedType, List<UUID> ids) {
        List<Object[]> counts = switch (normalizedType) {
            case "position" -> positionRawRepository.countByCanonicalIds(ids);
            case "location" -> locationRawRepository.countByCanonicalIds(ids);
            case "work-mode" -> workModeRawRepository.countByCanonicalIds(ids);
            default -> skillRawRepository.countByCanonicalIds(ids);
        };
        return toCountMap(counts);
    }

    private Map<UUID, Long> toCountMap(List<Object[]> counts) {
        Map<UUID, Long> map = new HashMap<>();
        for (Object[] row : counts) {
            map.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return map;
    }

    private String normalizeType(String type) {
        if (type == null)
            return "skill";
        String lower = type.trim().toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "position", "positions" -> "position";
            case "location", "locations" -> "location";
            case "work-mode", "work_mode", "workmode", "workmodes" -> "work-mode";
            default -> "skill";
        };
    }
}
