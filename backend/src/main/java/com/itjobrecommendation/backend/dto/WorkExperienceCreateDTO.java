package com.itjobrecommendation.backend.dto;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class WorkExperienceCreateDTO {
    @NotBlank(message = "Công ty không được để trống")
    @Size(max = 255, message = "Tên công ty không được vượt quá 255 ký tự")
    private String companyName;
    private UUID companyId;
    @Size(max = 8192)
    private String companySelectionToken;
    @Size(max = 14)
    private String taxCode;
    @NotNull(message = "Vị trí công việc không được để trống")
    private UUID posId;
    private UUID pfId;
    @NotNull(message = "Thời gian bắt đầu làm việc không được để trống")
    private LocalDate startAt;
    @PastOrPresent(message = "Thời gian kết thúc làm việc không được lớn hơn hiện tại.")
    private LocalDate endAt;

    @AssertTrue(message = "Thời gian kết thúc làm việc không được trước thời gian bắt đầu.")
    public boolean isEndAtValid() {
        return endAt == null || startAt == null || !endAt.isBefore(startAt);
    }
}
