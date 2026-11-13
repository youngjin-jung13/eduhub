package com.example.eduhub.course.domain;

/** 회차 운영 상태. (모집 상태인지 운영 상태인지는 미결이라 CourseStatus와 같은 이름을 쓴다.) */
public enum CourseSessionStatus {
  OPEN("운영중"),
  CLOSED("종료");

  private final String label;

  CourseSessionStatus(String label) {
    this.label = label;
  }

  public String getLabel() {
    return label;
  }
}
