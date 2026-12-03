package com.example.eduhub.course.api.dto;

import com.example.eduhub.course.domain.CourseCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** FR-03 과정 등록. 등록하면 바로 OPEN이다 (임시 저장 상태는 미결 Q10). */
@Schema(description = "과정 등록 요청")
public record CourseCreateRequest(
    @Schema(description = "과정명 (공백 제외 1자 이상, 200자 이하)", example = "클린 아키텍처")
        @NotBlank
        @Size(max = 200)
        String title,
    @Schema(description = "분류 코드", example = "DEVELOPMENT") @NotNull CourseCategory category) {}
