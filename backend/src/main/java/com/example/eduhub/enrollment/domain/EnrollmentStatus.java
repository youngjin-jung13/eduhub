package com.example.eduhub.enrollment.domain;

import java.util.Set;

/** 신청 상태 (FR-04 설계 §2.2). */
public enum EnrollmentStatus {
  CONFIRMED("확정"),
  WAITING("대기"),
  CANCELLED("취소"),
  COMPLETED("수료");

  /** 자리를 차지하는 상태: 확정 후 수료로 바뀌어도 정원 안의 인원이다. */
  public static final Set<EnrollmentStatus> SEAT_TAKING = Set.of(CONFIRMED, COMPLETED);

  private final String label;

  EnrollmentStatus(String label) {
    this.label = label;
  }

  public String getLabel() {
    return label;
  }

  public boolean takesSeat() {
    return SEAT_TAKING.contains(this);
  }
}
