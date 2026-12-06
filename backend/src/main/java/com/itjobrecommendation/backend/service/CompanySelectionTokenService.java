package com.itjobrecommendation.backend.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import tools.jackson.databind.ObjectMapper;

/** Signed provider snapshot, deliberately not an authentication JWT. */
@Service
public class CompanySelectionTokenService {
    private static final String PURPOSE = "company-selection.v1";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();
    private final ObjectMapper mapper;
    private final Clock clock;
    private final byte[] secret;
    private final long lifetimeSeconds;

    public CompanySelectionTokenService(ObjectMapper mapper, Clock clock,
            @Value("${app.company-selection.secret:${app.jwt.secret}}") String secret,
            @Value("${app.company-selection.expiration-seconds:3600}") long lifetimeSeconds) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32 || lifetimeSeconds < 1) {
            throw new IllegalStateException("Khóa ký lựa chọn công ty phải có ít nhất 32 byte và thời hạn phải dương");
        }
        this.mapper = mapper;
        this.clock = clock;
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.lifetimeSeconds = lifetimeSeconds;
    }

    public String issue(UUID accountId, String source, String name, String taxCode, String domain) {
        validateSelection(source, name, taxCode, domain);
        long now = clock.instant().getEpochSecond();
        String payload = ENCODER.encodeToString(mapper.writeValueAsBytes(Map.of(
                "purpose", PURPOSE, "sub", accountId.toString(), "source", source, "name", name,
                "taxCode", taxCode == null ? "" : taxCode, "domain", domain == null ? "" : domain,
                "iat", now, "exp", now + lifetimeSeconds)));
        return payload + "." + ENCODER.encodeToString(sign(payload));
    }

    public Selection verify(String token, UUID accountId) {
        try {
            if (token == null || token.length() > 8192) throw new IllegalArgumentException();
            String[] parts = token.split("\\.", -1);
            if (parts.length != 2 || !MessageDigest.isEqual(sign(parts[0]), DECODER.decode(parts[1]))) {
                throw new IllegalArgumentException();
            }
            var payload = mapper.readTree(DECODER.decode(parts[0]));
            if (!PURPOSE.equals(payload.path("purpose").asText())
                    || !accountId.toString().equals(payload.path("sub").asText())) {
                throw new IllegalArgumentException();
            }
            long now = clock.instant().getEpochSecond();
            long issued = payload.path("iat").asLong(-1);
            long expiry = payload.path("exp").asLong(0);
            if (issued < 0 || issued > now + 60 || expiry <= issued) throw new IllegalArgumentException();
            if (now >= expiry) {
                throw new IllegalArgumentException("Lựa chọn công ty đã hết hạn. Vui lòng tìm và chọn lại công ty.");
            }
            String source = payload.path("source").asText();
            String name = payload.path("name").asText();
            String taxCode = payload.path("taxCode").asText();
            String domain = payload.path("domain").asText();
            validateSelection(source, name, taxCode, domain);
            return new Selection(source, name, taxCode.isEmpty() ? null : taxCode, domain.isEmpty() ? null : domain);
        } catch (IllegalArgumentException ex) {
            if (ex.getMessage() != null && ex.getMessage().contains("hết hạn")) throw ex;
            throw new IllegalArgumentException("Lựa chọn công ty không hợp lệ. Vui lòng tìm và chọn lại công ty.");
        } catch (Exception ex) {
            throw new IllegalArgumentException("Lựa chọn công ty không hợp lệ. Vui lòng tìm và chọn lại công ty.");
        }
    }

    private static void validateSelection(String source, String name, String taxCode, String domain) {
        if (name == null || name.isBlank() || name.length() > 255) throw new IllegalArgumentException();
        if ("BIZNEXT".equals(source)) {
            if (taxCode == null || !taxCode.matches("[0-9]{10}([0-9]{3})?")) throw new IllegalArgumentException();
        } else if ("CLEARBIT".equals(source)) {
            if (domain == null || domain.length() > 253 || !domain.matches("(?i)[a-z0-9](?:[a-z0-9.-]*[a-z0-9])?\\.[a-z]{2,63}")) {
                throw new IllegalArgumentException();
            }
        } else throw new IllegalArgumentException();
    }

    private byte[] sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal((PURPOSE + "." + payload).getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể ký lựa chọn công ty", ex);
        }
    }

    public record Selection(String source, String name, String taxCode, String domain) {}
}
