package com.example.eduhub.course.service;

import java.util.Collection;
import java.util.Map;

/**
 * 회차별 확정 인원 집계 포트. course 도메인이 정의하고 enrollment 도메인이 구현한다 (FR-04).
 *
 * <p>컴파일 의존은 enrollment → course 한쪽뿐이고, 실행 시 호출만 course → enrollment 구현으로 흐른다 (NFR-07).
 */
public interface SessionSeatCounter {

  /** 회차별 확정 인원 수. 결과에 없는 회차는 0으로 본다. sessionIds는 비어 있지 않다. */
  Map<Long, Integer> countConfirmed(Collection<Long> sessionIds);
}
