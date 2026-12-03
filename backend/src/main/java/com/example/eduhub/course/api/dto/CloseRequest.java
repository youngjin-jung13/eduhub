package com.example.eduhub.course.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * FR-03 과정·회차 종료. version은 상태가 실제로 바뀔 때(OPEN → CLOSED)만 검사한다. 이미 종료된 대상이면 version과 관계없이 200(멱등).
 */
@Schema(description = "종료 요청")
public record CloseRequest(
    @Schema(description = "조회했을 때의 version (낙관적 락, 이미 종료됐으면 검사하지 않음)", example = "0") @NotNull
        Long version) {}
