package com.example.eduhub.course.api.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.domain.CourseSession;
import com.example.eduhub.course.domain.CourseSessionStatus;
import com.example.eduhub.course.domain.CourseStatus;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class CourseSessionResponseTest {

  @Test
  void from_convertsUtcToSeoulOffsetKeepingInstant() {
    // 2099-03-01T23:00Z = 2099-03-02T08:00+09:00 (UTC 기준으로는 전날)
    OffsetDateTime startsUtc = OffsetDateTime.parse("2099-03-01T23:00:00Z");
    OffsetDateTime endsUtc = OffsetDateTime.parse("2099-03-02T09:00:00Z");
    Course course = new Course("클린 아키텍처", CourseCategory.DEVELOPMENT, CourseStatus.OPEN);
    CourseSession session =
        new CourseSession(course, startsUtc, endsUtc, "온라인", 20, CourseSessionStatus.CLOSED);

    CourseSessionResponse response = CourseSessionResponse.from(session, 7);

    assertThat(response.startsAt().getOffset()).isEqualTo(ZoneOffset.ofHours(9));
    assertThat(response.startsAt().toString()).isEqualTo("2099-03-02T08:00+09:00");
    assertThat(response.startsAt().toInstant()).isEqualTo(startsUtc.toInstant());
    assertThat(response.endsAt().getOffset()).isEqualTo(ZoneOffset.ofHours(9));
    assertThat(response.endsAt().toInstant()).isEqualTo(endsUtc.toInstant());
    assertThat(response.location()).isEqualTo("온라인");
    assertThat(response.capacity()).isEqualTo(20);
    assertThat(response.remainingSeats()).isEqualTo(7);
    assertThat(response.status()).isEqualTo(CourseSessionStatus.CLOSED);
    assertThat(response.statusName()).isEqualTo("종료");
  }
}
