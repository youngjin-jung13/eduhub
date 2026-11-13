package com.example.eduhub.course.repository;

import com.example.eduhub.course.domain.CourseSession;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseSessionRepository extends JpaRepository<CourseSession, Long> {

  /** 과정의 회차를 시작 일시 오름차순, 같으면 ID 오름차순으로 조회한다 (FR-02 R3). */
  List<CourseSession> findByCourseIdOrderByStartsAtAscIdAsc(Long courseId);
}
