package com.itjobrecommendation.backend.exception;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleInvalidSelection(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("detail", ex.getMessage() == null ? "Dữ liệu không hợp lệ" : ex.getMessage()));
    }

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleLookupFailure(org.springframework.web.server.ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode())
                .body(Map.of("detail", ex.getReason() == null ? "Không thể tra cứu công ty" : ex.getReason()));
    }
    // BindException also covers validation/binding errors from multipart forms.
    @ExceptionHandler(BindException.class)
    public ResponseEntity<Map<String, Object>> handleValidationException(BindException ex) {
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> Map.of("field", error.getField(), "message", inputErrorMessage(error)))
                .distinct()
                .toList();
        String detail = errors.stream()
                .map(error -> error.get("message"))
                .distinct()
                .collect(Collectors.joining("\n"));
        if (detail.isBlank()) detail = "Thông tin nhập chưa hợp lệ. Vui lòng kiểm tra lại các trường.";

        return ResponseEntity.badRequest().body(Map.of(
                "detail", detail,
                "error_message", detail,
                "errors", errors));
    }

    private static final Pattern PROFILE_ITEM = Pattern.compile("^(degrees|workExperiences)\\[(\\d+)\\]\\.(.+)$");
    private static final Map<String, String> FIELD_LABELS = Map.ofEntries(
            Map.entry("degIssuedAt", "Ngày cấp bằng"),
            Map.entry("degMajor", "Chuyên ngành"),
            Map.entry("degInstitution", "Cơ sở đào tạo"),
            Map.entry("degSignedBy", "Người ký bằng"),
            Map.entry("degImage", "Ảnh chứng nhận"),
            Map.entry("qualId", "Học vị"),
            Map.entry("companyName", "Công ty"),
            Map.entry("companyId", "Công ty"),
            Map.entry("posId", "Vị trí công việc"),
            Map.entry("startAt", "Thời gian bắt đầu"),
            Map.entry("endAt", "Thời gian kết thúc"),
            Map.entry("exptSalMin", "Mức lương mong muốn"));

    private String inputErrorMessage(FieldError error) {
        String field = error.getField();
        String prefix = "";
        var item = PROFILE_ITEM.matcher(field);
        if (item.matches()) {
            prefix = (item.group(1).equals("degrees") ? "Bằng cấp " : "Kinh nghiệm làm việc ")
                    + (Integer.parseInt(item.group(2)) + 1) + ": ";
            field = item.group(3);
        }
        String label = FIELD_LABELS.getOrDefault(field, "Trường thông tin");
        if (error.isBindingFailure()) {
            // Do not expose Java type names or rejected input in conversion errors.
            String hint = field.equals("degIssuedAt") || field.equals("startAt") || field.equals("endAt")
                    ? " không hợp lệ. Vui lòng chọn một ngày hợp lệ."
                    : field.equals("exptSalMin")
                            ? " phải là số nguyên hợp lệ."
                            : " không hợp lệ. Vui lòng kiểm tra và chọn lại.";
            return prefix + label + hint;
        }
        return prefix + (error.getDefaultMessage() == null
                ? label + " không hợp lệ." : error.getDefaultMessage());
    }
}
