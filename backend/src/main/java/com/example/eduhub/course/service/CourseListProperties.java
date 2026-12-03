package com.example.eduhub.course.service;

import java.util.List;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 과정 목록 설정 (FR-03 결정 "관리자 목록 상단 고정", 데모용).
 *
 * <p>{@code eduhub.course-list.pinned-titles}: 관리자 목록({@code pinned=true})에서 맨 위에 고정할 과정명(설정 순서대로).
 * 값은 application-local.yml에만 둔다. 다른 프로필은 빈 목록이라 기존 정렬(ID 오름차순) 그대로다. 응답에는 노출하지 않는다.
 *
 * <ul>
 *   <li>과정명 비교는 <b>정확히 일치, 대소문자 구분</b>이다 (키워드 검색의 부분 일치·대소문자 무시와 다르다). 설정 값의 앞뒤 공백만 제거한다.
 *   <li>YAML 목록(또는 {@code pinned-titles[0]}, {@code pinned-titles[1]}처럼 인덱스 키)으로만 설정한다. 한 줄 문자열로 주면
 *       쉼표에서 나뉘어 다른 과정명이 된다.
 *   <li>빈 값과 중복은 버린다 (먼저 나온 순서 유지).
 * </ul>
 */
@ConfigurationProperties(prefix = "eduhub.course-list")
public record CourseListProperties(List<String> pinnedTitles) {

  public CourseListProperties {
    pinnedTitles =
        pinnedTitles == null
            ? List.of()
            : pinnedTitles.stream()
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(t -> !t.isEmpty())
                .distinct()
                .toList();
  }
}
