package com.example.eduhub.enrollment.api.dto;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

@Schema(description = "수료 처리 요청")
public record CompletionRequest(
    @ArraySchema(
            schema = @Schema(description = "신청 ID", example = "10"),
            arraySchema = @Schema(description = "처리할 신청 ID 목록 (1~500개)"))
        @NotEmpty
        @Size(max = 500)
        List<@NotNull @Positive Long> enrollmentIds) {}
