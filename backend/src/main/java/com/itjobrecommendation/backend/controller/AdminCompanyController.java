package com.itjobrecommendation.backend.controller;

import com.itjobrecommendation.backend.dto.AdminCompanyDTO.*;
import com.itjobrecommendation.backend.service.AdminCompanyService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin/companies")
@RequiredArgsConstructor
public class AdminCompanyController {
    private final AdminCompanyService service;

    @GetMapping
    public Page<CompanyView> list(@RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "all") String comparison, @RequestParam(required = false) UUID excludeId,
            @PageableDefault(size = 20) Pageable pageable) {
        return service.list(search, comparison, excludeId, bounded(pageable));
    }

    @GetMapping("/{id}")
    public CompanyView detail(@PathVariable UUID id) {
        return service.detail(id);
    }

    @GetMapping("/{id}/jobs")
    public Page<JobView> jobs(@PathVariable UUID id, @RequestParam(defaultValue = "") String search,
            @PageableDefault(size = 5) Pageable pageable) {
        return service.jobs(id, search, bounded(pageable));
    }

    @GetMapping("/{id}/members")
    public Page<Member> members(@PathVariable UUID id, @RequestParam(defaultValue = "") String search,
            @PageableDefault(size = 5) Pageable pageable) {
        return service.members(id, search, bounded(pageable));
    }

    @PutMapping(path = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> update(@PathVariable UUID id, @RequestParam String name,
            @RequestPart(required = false) MultipartFile logo) {
        service.update(id, name, logo);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/merge")
    public ResponseEntity<Void> merge(@PathVariable UUID id, @Valid @RequestBody MergeRequest request) {
        service.merge(id, request.targetId());
        return ResponseEntity.noContent().build();
    }

    private static Pageable bounded(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), Math.min(100, pageable.getPageSize()));
    }

    public record MergeRequest(@NotNull UUID targetId) {
    }
}
