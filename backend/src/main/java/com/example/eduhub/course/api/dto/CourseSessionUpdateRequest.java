package com.example.eduhub.course.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

/** FR-03 회차 수정 (전체 수정). version이 현재 값과 다르면 409 CONCURRENT_MODIFICATION. */
@Schema(description = "회차 수정 요청")
public record CourseSessionUpdateRequest(
    @Schema(description = "시작 일시 (오프셋 필수)", example = "2099-03-02T09:00:00+09:00") @NotNull
        OffsetDateTime startsAt,
    @Schema(description = "종료 일시 (오프셋 필수, 시작 일시보다 뒤)", example = "2099-03-02T18:00:00+09:00")
        @NotNull
        OffsetDateTime endsAt,
    @Schema(description = "장소 (공백 제외 1자 이상, 200자 이하)", example = "본사 3층 대회의실")
        @NotBlank
        @Size(max = 200)
        String location,
    @Schema(description = "정원 (1 이상, 확정 인원보다 작게 줄일 수 없음)", example = "20") @NotNull @Positive
        Integer capacity,
    @Schema(description = "조회했을 때의 회차 version (낙관적 락)", example = "0") @NotNull Long version) {}
