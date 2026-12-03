package com.example.eduhub.enrollment.api.dto;

import com.example.eduhub.course.domain.CourseSessionStatus;
import com.example.eduhub.course.service.SessionSummary;
import com.example.eduhub.enrollment.domain.EnrollmentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "회차 명단 (FR-08)")
public record SessionRosterResponse(
    @Schema(description = "회차 ID", example = "3") Long sessionId,
    @Schema(description = "과정 ID", example = "1") Long courseId,
    @Schema(description = "과정명", example = "Git 협업 기초") String courseTitle,
    @Schema(description = "시작 일시 (Asia/Seoul)") OffsetDateTime startsAt,
    @Schema(description = "종료 일시 (Asia/Seoul)") OffsetDateTime endsAt,
    @Schema(description = "장소", example = "본사 2층 교육장") String location,
    @Schema(description = "정원", example = "10") int capacity,
    @Schema(description = "회차 상태 코드", example = "OPEN") CourseSessionStatus sessionStatus,
    @Schema(description = "회차 상태 이름", example = "운영중") String sessionStatusName,
    @Schema(description = "수료 인원", example = "1") int completedCount,
    @Schema(description = "확정자(확정·수료), 신청 순") List<RosterEntryResponse> confirmed,
    @Schema(description = "대기자, 대기 순번 순") List<RosterEntryResponse> waiting) {

  public static SessionRosterResponse of(
      SessionSummary session,
      List<RosterEntryResponse> confirmed,
      List<RosterEntryResponse> waiting) {
    int completed =
        (int) confirmed.stream().filter(e -> e.status() == EnrollmentStatus.COMPLETED).count();
    return new SessionRosterResponse(
        session.sessionId(),
        session.courseId(),
        session.courseTitle(),
        session.startsAt(),
        session.endsAt(),
        session.location(),
        session.capacity(),
        session.status(),
        session.status().getLabel(),
        completed,
        confirmed,
        waiting);
  }
}
