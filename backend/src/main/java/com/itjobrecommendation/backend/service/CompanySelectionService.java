package com.itjobrecommendation.backend.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.itjobrecommendation.backend.dto.WorkExperienceCreateDTO;
import com.itjobrecommendation.backend.entity.Company;
import com.itjobrecommendation.backend.repository.CompanyRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CompanySelectionService {
    private final CompanyRepository repository;
    private final CompanySelectionTokenService tokens;
    private final AccountService accounts;

    @Transactional
    public Company resolve(WorkExperienceCreateDTO dto) {
        if (dto.getCompanyId() != null) {
            return repository.findById(dto.getCompanyId())
                    .orElseThrow(() -> new IllegalArgumentException("Công ty đã chọn không tồn tại. Vui lòng chọn lại."));
        }
        var selection = tokens.verify(dto.getCompanySelectionToken(), accounts.getCurrentAccount().getId());
        String key = selectionKey(selection);
        var existing = selection.taxCode() != null
                ? repository.findByTaxCode(selection.taxCode()) : repository.findBySelectionKey(key);
        if (existing.isPresent()) return existing.get();
        repository.insertVerified(UUID.randomUUID(), selection.name(), CompanyNameNormalizer.normalize(selection.name()),
                selection.taxCode(), selection.domain(), key);
        return (selection.taxCode() != null ? repository.findByTaxCode(selection.taxCode()) : repository.findBySelectionKey(key))
                .orElseThrow(() -> new IllegalStateException("Không thể lưu công ty. Vui lòng thử lại."));
    }

    private String selectionKey(CompanySelectionTokenService.Selection selection) {
        String identity = selection.taxCode() != null ? "BIZNEXT:VN:" + selection.taxCode()
                : "CLEARBIT:" + selection.domain().toLowerCase(Locale.ROOT) + ":"
                        + Normalizer.normalize(selection.name(), Normalizer.Form.NFKC).strip().toLowerCase(Locale.ROOT);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
