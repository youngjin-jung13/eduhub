package com.example.eduhub.enrollment.api.dto;

import com.example.eduhub.common.config.ClockConfig;
import com.example.eduhub.enrollment.domain.Enrollment;
import com.example.eduhub.enrollment.domain.EnrollmentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

@Schema(description = "명단의 신청자 한 명")
public record RosterEntryResponse(
    @Schema(description = "신청 ID", example = "10") Long enrollmentId,
    @Schema(description = "사번", example = "E1001") String userId,
    @Schema(description = "이름", example = "김사원") String userName,
    @Schema(description = "부서 (없으면 null)", example = "개발1팀") String department,
    @Schema(description = "신청 상태 코드", example = "CONFIRMED") EnrollmentStatus status,
    @Schema(description = "신청 상태 이름", example = "확정") String statusName,
    @Schema(description = "대기 순번 (대기자만, 1부터)", example = "1", nullable = true)
        Integer waitingNumber,
    @Schema(description = "신청 일시 (Asia/Seoul)", example = "2099-03-01T10:00:00+09:00")
        OffsetDateTime enrolledAt) {

  public static RosterEntryResponse from(Enrollment e, Integer waitingNumber) {
    return new RosterEntryResponse(
        e.getId(),
        e.getUserId(),
        e.getUserName(),
        e.getDepartment(),
        e.getStatus(),
        e.getStatus().getLabel(),
        waitingNumber,
        e.getCreatedAt().atZoneSameInstant(ClockConfig.SERVICE_ZONE).toOffsetDateTime());
  }
}
