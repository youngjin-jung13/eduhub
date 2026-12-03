package com.example.eduhub.course.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

/**
 * FR-03 회차 등록. 일시는 오프셋을 포함한 ISO-8601이어야 한다 (오프셋 없으면 400). 종료 일시 &gt; 시작 일시, 시작 일시 &gt; 현재는 서비스가
 * 검사한다.
 */
@Schema(description = "회차 등록 요청")
public record CourseSessionCreateRequest(
    @Schema(description = "시작 일시 (오프셋 필수)", example = "2099-03-02T09:00:00+09:00") @NotNull
        OffsetDateTime startsAt,
    @Schema(description = "종료 일시 (오프셋 필수, 시작 일시보다 뒤)", example = "2099-03-02T18:00:00+09:00")
        @NotNull
        OffsetDateTime endsAt,
    @Schema(description = "장소 (공백 제외 1자 이상, 200자 이하)", example = "본사 3층 대회의실")
        @NotBlank
        @Size(max = 200)
        String location,
    @Schema(description = "정원 (1 이상)", example = "20") @NotNull @Positive Integer capacity) {}
