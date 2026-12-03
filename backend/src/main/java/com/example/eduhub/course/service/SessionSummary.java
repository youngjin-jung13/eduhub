package com.example.eduhub.course.service;

import com.example.eduhub.common.config.ClockConfig;
import com.example.eduhub.course.domain.CourseSession;
import com.example.eduhub.course.domain.CourseSessionStatus;
import java.time.OffsetDateTime;

/** 다른 도메인(enrollment)에 넘기는 회차 요약. 엔티티를 도메인 밖으로 내보내지 않기 위한 값 객체다. 일시는 Asia/Seoul로 변환해 둔다. */
public record SessionSummary(
    Long sessionId,
    Long courseId,
    String courseTitle,
    OffsetDateTime startsAt,
    OffsetDateTime endsAt,
    String location,
    int capacity,
    CourseSessionStatus status) {

  /** 트랜잭션 안에서 호출한다 (session.getCourse()가 LAZY). */
  static SessionSummary from(CourseSession session) {
    return new SessionSummary(
        session.getId(),
        session.getCourse().getId(),
        session.getCourse().getTitle(),
        toServiceZone(session.getStartsAt()),
        toServiceZone(session.getEndsAt()),
        session.getLocation(),
        session.getCapacity(),
        session.getStatus());
  }

  private static OffsetDateTime toServiceZone(OffsetDateTime value) {
    return value.atZoneSameInstant(ClockConfig.SERVICE_ZONE).toOffsetDateTime();
  }
}
