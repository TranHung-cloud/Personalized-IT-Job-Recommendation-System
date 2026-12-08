package com.itjobrecommendation.backend.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

@Service
@RequiredArgsConstructor
public class MediaService {

    private static final Set<String> ALLOWED_IMAGE_TYPES = Set.of(
            MediaType.IMAGE_JPEG_VALUE,
            MediaType.IMAGE_PNG_VALUE,
            "image/webp");

    private final S3Client s3Client;

    @Value("${aws.s3.bucket}")
    private String bucket;

    public String uploadCertificationImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Hình ảnh không được để trống");
        }

        String contentType = file.getContentType();
        if (!StringUtils.hasText(contentType)
                || !ALLOWED_IMAGE_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Chỉ hỗ trợ hình ảnh JPEG, PNG và WebP");
        }

        String key = "user-certifications/" + UUID.randomUUID();
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType(contentType)
                .build();

        try {
            s3Client.putObject(request, RequestBody.fromInputStream(file.getInputStream(), file.getSize()));
            return key;
        } catch (IOException | SdkException e) {
            throw new MediaStorageException("Tải lên hình ảnh bằng cấp thất bại", e);
        }
    }

    public void delete(String key) {
        if (!StringUtils.hasText(key)) {
            throw new IllegalArgumentException("Key không được để trống");
        }
        try {
            s3Client.deleteObject(builder -> builder.bucket(bucket).key(key));
        } catch (SdkException e) {
            throw new MediaStorageException("Xóa hình ảnh bằng cấp thất bại", e);
        }
    }

    public String uploadCompanyLogo(MultipartFile file) {
        String contentType = file.getContentType();
        if (file.isEmpty() || file.getSize() > 5 * 1024 * 1024)
            throw new IllegalArgumentException("Logo phải có dung lượng từ 1 byte đến 5 MB.");
        if (contentType == null || !ALLOWED_IMAGE_TYPES.contains(contentType.toLowerCase(Locale.ROOT)))
            throw new IllegalArgumentException("Logo chỉ hỗ trợ ảnh JPEG, PNG hoặc WebP.");
        String key = "company-logos/" + UUID.randomUUID();
        try {
            s3Client.putObject(PutObjectRequest.builder().bucket(bucket).key(key).contentType(contentType).build(),
                    RequestBody.fromInputStream(file.getInputStream(), file.getSize()));
            return key;
        } catch (IOException | SdkException ex) {
            throw new MediaStorageException("Tải logo công ty thất bại", ex);
        }
    }

    public String getRawJobDescriptionJson(String key) {
        if (!StringUtils.hasText(key)) {
            throw new IllegalArgumentException("Key không được để trống");
        }

        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .build();

        try {
            return s3Client.getObjectAsBytes(request).asString(StandardCharsets.UTF_8);
        } catch (SdkException e) {
            throw new MediaStorageException("lấy dữ liệu mô tả công việc thất bại", e);
        }
    }

    public StoredImage getCertificationImage(String key) {
        if (!StringUtils.hasText(key)) {
            throw new IllegalArgumentException("Object key must not be blank");
        }

        String objectKey = key.startsWith("user-certifications/")
                ? key
                : "user-certifications/" + key;
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .build();

        try {
            ResponseBytes<GetObjectResponse> response = s3Client.getObjectAsBytes(request);
            String contentType = response.response().contentType();
            return new StoredImage(
                    response.asByteArray(),
                    StringUtils.hasText(contentType) ? contentType : MediaType.APPLICATION_OCTET_STREAM_VALUE);
        } catch (SdkException e) {
            throw new MediaStorageException("Failed to get certification image", e);
        }
    }

    public StoredImage getLogoImage(String key) {
        if (!StringUtils.hasText(key)) {
            throw new IllegalArgumentException("Object key must not be blank");
        }

        String objectKey = key.startsWith("company-logos/")
                ? key
                : "company-logos/" + key;
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .build();

        try {
            ResponseBytes<GetObjectResponse> response = s3Client.getObjectAsBytes(request);
            String contentType = response.response().contentType();
            return new StoredImage(
                    response.asByteArray(),
                    StringUtils.hasText(contentType) ? contentType : MediaType.APPLICATION_OCTET_STREAM_VALUE);
        } catch (SdkException e) {
            throw new MediaStorageException("Failed to get logo image", e);
        }
    }

    public record StoredImage(byte[] bytes, String contentType) {
    }

    public static class MediaStorageException extends RuntimeException {
        public MediaStorageException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
