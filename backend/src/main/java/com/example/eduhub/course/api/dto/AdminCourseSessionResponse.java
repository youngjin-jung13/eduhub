package com.example.eduhub.course.api.dto;

import com.example.eduhub.common.config.ClockConfig;
import com.example.eduhub.course.domain.CourseSession;
import com.example.eduhub.course.domain.CourseSessionStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

@Schema(description = "관리자용 회차 (version 포함)")
public record AdminCourseSessionResponse(
    @Schema(description = "회차 ID", example = "3") Long id,
    @Schema(description = "과정 ID", example = "1") Long courseId,
    @Schema(description = "시작 일시 (Asia/Seoul)", example = "2099-03-02T09:00:00+09:00")
        OffsetDateTime startsAt,
    @Schema(description = "종료 일시 (Asia/Seoul)", example = "2099-03-02T18:00:00+09:00")
        OffsetDateTime endsAt,
    @Schema(description = "장소", example = "본사 3층 대회의실") String location,
    @Schema(description = "정원", example = "20") int capacity,
    @Schema(description = "남은 자리 (조회 시점 값)", example = "5") int remainingSeats,
    @Schema(description = "회차 상태 코드", example = "OPEN") CourseSessionStatus status,
    @Schema(description = "회차 상태 이름", example = "운영중") String statusName,
    @Schema(description = "version (수정·종료 요청에 그대로 보낸다)", example = "0") long version) {

  /**
   * 일시는 Asia/Seoul로 명시 변환한다 (FR-02 R6). 과정은 지연 로딩 프록시의 식별자만 읽는다. 회차만 잠근 흐름에서 과정 행을 읽어 1차 캐시에 올리지
   * 않도록 courseId 외의 과정 필드는 건드리지 않는다.
   */
  public static AdminCourseSessionResponse from(CourseSession session, int remainingSeats) {
    return new AdminCourseSessionResponse(
        session.getId(),
        session.getCourse().getId(),
        toServiceZone(session.getStartsAt()),
        toServiceZone(session.getEndsAt()),
        session.getLocation(),
        session.getCapacity(),
        remainingSeats,
        session.getStatus(),
        session.getStatus().getLabel(),
        session.getVersion());
  }

  private static OffsetDateTime toServiceZone(OffsetDateTime value) {
    return value.atZoneSameInstant(ClockConfig.SERVICE_ZONE).toOffsetDateTime();
  }
}
