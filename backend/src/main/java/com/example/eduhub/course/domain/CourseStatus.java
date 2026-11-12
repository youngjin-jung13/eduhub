package com.example.eduhub.course.domain;

/** 교육과정 운영 상태. */
public enum CourseStatus {
  OPEN("운영중"),
  CLOSED("종료");

  private final String label;

  CourseStatus(String label) {
    this.label = label;
  }

  public String getLabel() {
    return label;
  }
}
