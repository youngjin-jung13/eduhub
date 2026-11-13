package com.example.eduhub.course.api.dto;

import com.example.eduhub.common.config.ClockConfig;
import com.example.eduhub.course.domain.CourseSession;
import com.example.eduhub.course.domain.CourseSessionStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

@Schema(description = "회차")
public record CourseSessionResponse(
    @Schema(description = "회차 ID", example = "3") Long id,
    @Schema(description = "시작 일시 (Asia/Seoul)", example = "2099-03-02T09:00:00+09:00")
        OffsetDateTime startsAt,
    @Schema(description = "종료 일시 (Asia/Seoul)", example = "2099-03-02T18:00:00+09:00")
        OffsetDateTime endsAt,
    @Schema(description = "장소", example = "본사 3층 대회의실") String location,
    @Schema(description = "정원", example = "20") int capacity,
    @Schema(description = "남은 자리 (조회 시점 값, 실제 신청 가능 여부는 신청 시 판정)", example = "5")
        int remainingSeats,
    @Schema(description = "회차 상태 코드", example = "OPEN") CourseSessionStatus status,
    @Schema(description = "회차 상태 이름", example = "운영중") String statusName) {

  /**
   * 일시는 저장·조회 방식(DB 방언)과 무관하게 Asia/Seoul로 명시 변환한다 (FR-02 R6). 쿼리 추가를 막기 위해 session.getCourse()를
   * 건드리지 않는다.
   */
  public static CourseSessionResponse from(CourseSession session, int remainingSeats) {
    return new CourseSessionResponse(
        session.getId(),
        toServiceZone(session.getStartsAt()),
        toServiceZone(session.getEndsAt()),
        session.getLocation(),
        session.getCapacity(),
        remainingSeats,
        session.getStatus(),
        session.getStatus().getLabel());
  }

  private static OffsetDateTime toServiceZone(OffsetDateTime value) {
    return value.atZoneSameInstant(ClockConfig.SERVICE_ZONE).toOffsetDateTime();
  }
}
