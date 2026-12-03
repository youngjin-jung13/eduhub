package com.example.eduhub.course.api.dto;

import com.example.eduhub.course.domain.CourseCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** FR-03 과정 수정 (전체 수정). version이 현재 값과 다르면 409 CONCURRENT_MODIFICATION. */
@Schema(description = "과정 수정 요청")
public record CourseUpdateRequest(
    @Schema(description = "과정명 (공백 제외 1자 이상, 200자 이하)", example = "클린 아키텍처")
        @NotBlank
        @Size(max = 200)
        String title,
    @Schema(description = "분류 코드", example = "DEVELOPMENT") @NotNull CourseCategory category,
    @Schema(description = "조회했을 때의 과정 version (낙관적 락)", example = "0") @NotNull Long version) {}
