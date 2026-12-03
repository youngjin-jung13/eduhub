package com.example.eduhub.enrollment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** FR-08 수료 처리 결과 (D-05: 되는 사람만 처리하고, 안 된 사람은 사유와 함께 돌려준다). */
@Schema(description = "수료 처리 결과")
public record CompletionResultResponse(
    @Schema(description = "수료 처리한 신청 ID (요청 순서)") List<Long> completed,
    @Schema(description = "처리하지 않은 신청과 사유 (요청 순서)") List<Failure> failed) {

  @Schema(description = "처리하지 않은 신청")
  public record Failure(
      @Schema(description = "신청 ID", example = "12") Long enrollmentId,
      @Schema(description = "사번 (이 회차 신청이 아니면 null)", example = "E1004", nullable = true)
          String userId,
      @Schema(description = "이름 (이 회차 신청이 아니면 null)", example = "정사원", nullable = true)
          String userName,
      @Schema(description = "사유", example = "대기 중인 신청") String reason) {}
}
