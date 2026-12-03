package com.example.eduhub.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.eduhub.common.error.BusinessException;
import com.example.eduhub.common.error.ErrorCode;
import com.example.eduhub.course.api.dto.CourseDetailResponse;
import com.example.eduhub.course.api.dto.CourseResponse;
import com.example.eduhub.course.api.dto.CourseSessionResponse;
import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.domain.CourseSession;
import com.example.eduhub.course.domain.CourseSessionStatus;
import com.example.eduhub.course.domain.CourseStatus;
import com.example.eduhub.course.repository.CourseRepository;
import com.example.eduhub.course.repository.CourseSessionRepository;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CourseServiceTest {

  private static final Long COURSE_ID = 1L;

  @Mock private CourseRepository courseRepository;
  @Mock private CourseSessionRepository courseSessionRepository;
  @Mock private ObjectProvider<SessionSeatCounter> seatCounterProvider;
  @Mock private SessionSeatCounter seatCounter;

  /** 생성자 주입용 빈 설정 (record라 @InjectMocks가 직접 만들지 못한다). */
  @Spy private CourseListProperties courseListProperties = new CourseListProperties(List.of());

  @InjectMocks private CourseService courseService;

  // ---- getDetail (FR-02) ----

  @Test
  void getDetail_returnsCourseAndSessionsInRepositoryOrder() {
    Course course = course(COURSE_ID, "클린 아키텍처", CourseStatus.OPEN);
    CourseSession first = session(course, 10L, "2099-03-02T09:00:00+09:00", 30);
    CourseSession second = session(course, 11L, "2099-04-06T09:00:00+09:00", 20);
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(COURSE_ID))
        .thenReturn(List.of(first, second));
    when(seatCounterProvider.getIfAvailable()).thenReturn(seatCounter);
    when(seatCounter.countConfirmed(anyCollection())).thenReturn(Map.of());

    CourseDetailResponse detail = courseService.getDetail(COURSE_ID);

    assertThat(detail.id()).isEqualTo(COURSE_ID);
    assertThat(detail.title()).isEqualTo("클린 아키텍처");
    assertThat(detail.categoryName()).isEqualTo("개발");
    assertThat(detail.statusName()).isEqualTo("운영중");
    assertThat(detail.sessions()).extracting(CourseSessionResponse::id).containsExactly(10L, 11L);
    assertThat(detail.sessions())
        .extracting(CourseSessionResponse::remainingSeats)
        .containsExactly(30, 20);
    assertThat(detail.sessions().get(0).location()).isEqualTo("본사 3층 대회의실");
    assertThat(detail.sessions().get(0).status()).isEqualTo(CourseSessionStatus.OPEN);
    assertThat(detail.sessions().get(0).statusName()).isEqualTo("운영중");
  }

  @Test
  void getDetail_unknownCourse_throwsCourseNotFound() {
    when(courseRepository.findById(99L)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> courseService.getDetail(99L))
        .isInstanceOfSatisfying(
            BusinessException.class,
            ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.COURSE_NOT_FOUND));
    verifyNoInteractions(courseSessionRepository, seatCounterProvider);
  }

  @Test
  void getDetail_noSessions_returnsEmptyListWithoutCallingCounter() {
    Course course = course(COURSE_ID, "Spring Boot 기초", CourseStatus.OPEN);
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(COURSE_ID))
        .thenReturn(List.of());

    CourseDetailResponse detail = courseService.getDetail(COURSE_ID);

    assertThat(detail.sessions()).isEmpty();
    verifyNoInteractions(seatCounterProvider, seatCounter);
  }

  @Test
  void getDetail_noCounterBean_remainingEqualsCapacity() {
    Course course = course(COURSE_ID, "클린 아키텍처", CourseStatus.OPEN);
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(COURSE_ID))
        .thenReturn(List.of(session(course, 10L, "2099-03-02T09:00:00+09:00", 25)));
    when(seatCounterProvider.getIfAvailable()).thenReturn(null);

    CourseDetailResponse detail = courseService.getDetail(COURSE_ID);

    assertThat(detail.sessions().get(0).remainingSeats()).isEqualTo(25);
  }

  @Test
  void getDetail_appliesConfirmedCounts_missingSessionMeansZero() {
    Course course = course(COURSE_ID, "클린 아키텍처", CourseStatus.OPEN);
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(COURSE_ID))
        .thenReturn(
            List.of(
                session(course, 10L, "2099-03-02T09:00:00+09:00", 30),
                session(course, 11L, "2099-04-06T09:00:00+09:00", 20)));
    when(seatCounterProvider.getIfAvailable()).thenReturn(seatCounter);
    when(seatCounter.countConfirmed(anyCollection())).thenReturn(Map.of(10L, 12));

    CourseDetailResponse detail = courseService.getDetail(COURSE_ID);

    assertThat(detail.sessions())
        .extracting(CourseSessionResponse::remainingSeats)
        .containsExactly(18, 20);
  }

  @Test
  void getDetail_confirmedOverCapacity_clampsToZero() {
    Course course = course(COURSE_ID, "클린 아키텍처", CourseStatus.OPEN);
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(COURSE_ID))
        .thenReturn(List.of(session(course, 10L, "2099-03-02T09:00:00+09:00", 5)));
    when(seatCounterProvider.getIfAvailable()).thenReturn(seatCounter);
    when(seatCounter.countConfirmed(anyCollection())).thenReturn(Map.of(10L, 8));

    CourseDetailResponse detail = courseService.getDetail(COURSE_ID);

    assertThat(detail.sessions().get(0).remainingSeats()).isZero();
  }

  @Test
  @SuppressWarnings("unchecked")
  void getDetail_callsCounterOnceWithAllSessionIds() {
    Course course = course(COURSE_ID, "클린 아키텍처", CourseStatus.OPEN);
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(COURSE_ID))
        .thenReturn(
            List.of(
                session(course, 10L, "2099-03-02T09:00:00+09:00", 30),
                session(course, 11L, "2099-04-06T09:00:00+09:00", 20),
                session(course, 12L, "2099-05-04T09:00:00+09:00", 10)));
    when(seatCounterProvider.getIfAvailable()).thenReturn(seatCounter);
    when(seatCounter.countConfirmed(anyCollection())).thenReturn(Map.of());

    courseService.getDetail(COURSE_ID);

    ArgumentCaptor<Collection<Long>> ids = ArgumentCaptor.forClass(Collection.class);
    verify(seatCounter, times(1)).countConfirmed(ids.capture());
    assertThat(ids.getValue()).containsExactlyInAnyOrder(10L, 11L, 12L);
  }

  @Test
  void getDetail_closedCourse_isStillReturned() {
    Course course = course(COURSE_ID, "테스트 주도 개발", CourseStatus.CLOSED);
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(COURSE_ID))
        .thenReturn(List.of());

    CourseDetailResponse detail = courseService.getDetail(COURSE_ID);

    assertThat(detail.status()).isEqualTo(CourseStatus.CLOSED);
    assertThat(detail.statusName()).isEqualTo("종료");
  }

  @Test
  void getDetail_counterReturnsNullMap_fails() {
    Course course = course(COURSE_ID, "클린 아키텍처", CourseStatus.OPEN);
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(COURSE_ID))
        .thenReturn(List.of(session(course, 10L, "2099-03-02T09:00:00+09:00", 5)));
    when(seatCounterProvider.getIfAvailable()).thenReturn(seatCounter);
    when(seatCounter.countConfirmed(anyCollection())).thenReturn(null);

    assertThatThrownBy(() -> courseService.getDetail(COURSE_ID))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void getDetail_counterReturnsNullValue_treatedAsZero() {
    Course course = course(COURSE_ID, "클린 아키텍처", CourseStatus.OPEN);
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(COURSE_ID))
        .thenReturn(
            List.of(
                session(course, 10L, "2099-03-02T09:00:00+09:00", 5),
                session(course, 11L, "2099-04-06T09:00:00+09:00", 7)));
    when(seatCounterProvider.getIfAvailable()).thenReturn(seatCounter);
    Map<Long, Integer> counts = new HashMap<>();
    counts.put(10L, null);
    counts.put(11L, 2);
    when(seatCounter.countConfirmed(anyCollection())).thenReturn(counts);

    CourseDetailResponse detail = courseService.getDetail(COURSE_ID);

    assertThat(detail.sessions())
        .extracting(CourseSessionResponse::remainingSeats)
        .containsExactly(5, 5);
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void getDetail_noCounterBean_warnsOnlyOnce(CapturedOutput output) {
    Course course = course(COURSE_ID, "클린 아키텍처", CourseStatus.OPEN);
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(COURSE_ID))
        .thenReturn(List.of(session(course, 10L, "2099-03-02T09:00:00+09:00", 5)));
    when(seatCounterProvider.getIfAvailable()).thenReturn(null);

    courseService.getDetail(COURSE_ID);
    courseService.getDetail(COURSE_ID);

    assertThat(output.getAll().split("SessionSeatCounter bean is not available", -1)).hasSize(2);
  }

  // ---- search (FR-01) ----
  // 저장소를 mock하므로 검색 조건(필터링) 자체는 검증하지 않는다. 필터링은 CourseControllerTest가 시드로 검증한다.

  @Test
  @SuppressWarnings("unchecked")
  void search_passesPageableAndMapsCoursesToResponses() {
    Pageable pageable = PageRequest.of(0, 10);
    stubFindAll(pageable, course(1L, "클린 아키텍처", CourseStatus.OPEN));

    Page<CourseResponse> page = courseService.search(null, null, pageable);

    assertThat(page.getContent()).extracting(CourseResponse::title).containsExactly("클린 아키텍처");
    assertThat(page.getContent().get(0).categoryName()).isEqualTo("개발");
    verify(courseRepository).findAll(any(Specification.class), eq(pageable));
  }

  @Test
  void search_blankKeywordWithCategory_returnsMappedPage() {
    Pageable pageable = PageRequest.of(0, 10);
    stubFindAll(pageable, course(2L, "Kotlin 입문", CourseStatus.OPEN));

    Page<CourseResponse> page = courseService.search("  ", CourseCategory.DEVELOPMENT, pageable);

    assertThat(page.getContent()).extracting(CourseResponse::id).containsExactly(2L);
  }

  @Test
  void search_withKeyword_keepsPagingMetadata() {
    Pageable pageable = PageRequest.of(0, 10);
    stubFindAll(pageable, course(2L, "Kotlin 입문", CourseStatus.OPEN));

    Page<CourseResponse> page = courseService.search(" kotlin ", null, pageable);

    assertThat(page.getTotalElements()).isEqualTo(1);
    assertThat(page.getNumber()).isZero();
    assertThat(page.getContent().get(0).statusName()).isEqualTo("운영중");
  }

  // ---- search: 관리자 목록 상단 고정 (실제 정렬은 CoursePinnedListTest가 시드로 검증) ----

  @Test
  @SuppressWarnings("unchecked")
  void search_pinnedWithConfiguredTitles_usesUnsortedPageWithSameNumberAndSize() {
    CourseService service = serviceWithPinnedTitles(List.of("통계 기초"));
    Pageable pageable = PageRequest.of(2, 5, Sort.by("id"));
    when(courseRepository.findAll(any(Specification.class), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(course(15L, "통계 기초", CourseStatus.OPEN))));

    Page<CourseResponse> page = service.search(null, null, null, true, pageable);

    assertThat(page.getContent()).extracting(CourseResponse::title).containsExactly("통계 기초");
    ArgumentCaptor<Pageable> used = ArgumentCaptor.forClass(Pageable.class);
    verify(courseRepository).findAll(any(Specification.class), used.capture());
    assertThat(used.getValue().getPageNumber()).isEqualTo(2);
    assertThat(used.getValue().getPageSize()).isEqualTo(5);
    assertThat(used.getValue().getSort().isUnsorted()).isTrue();
  }

  @Test
  @SuppressWarnings("unchecked")
  void search_notPinned_passesPageableAsIs() {
    CourseService service = serviceWithPinnedTitles(List.of("통계 기초"));
    Pageable pageable = PageRequest.of(0, 10, Sort.by("id"));
    stubFindAll(pageable, course(1L, "클린 아키텍처", CourseStatus.OPEN));

    service.search(null, null, null, false, pageable);
    service.search(null, null, null, pageable);

    verify(courseRepository, times(2)).findAll(any(Specification.class), eq(pageable));
  }

  @Test
  @SuppressWarnings("unchecked")
  void search_pinnedWithoutConfiguredTitles_passesPageableAsIs() {
    CourseService service = serviceWithPinnedTitles(List.of());
    Pageable pageable = PageRequest.of(0, 10, Sort.by("id"));
    stubFindAll(pageable, course(1L, "클린 아키텍처", CourseStatus.OPEN));

    service.search(null, null, null, true, pageable);

    verify(courseRepository).findAll(any(Specification.class), eq(pageable));
  }

  @Test
  void courseListProperties_nullOrBlankTitles_areDropped() {
    assertThat(new CourseListProperties(null).pinnedTitles()).isEmpty();
    assertThat(
            new CourseListProperties(Arrays.asList("a", " ", null, " a ", "b", "\tb\n"))
                .pinnedTitles())
        .containsExactly("a", "b");
  }

  private CourseService serviceWithPinnedTitles(List<String> titles) {
    return new CourseService(
        courseRepository,
        courseSessionRepository,
        seatCounterProvider,
        new CourseListProperties(titles));
  }

  @SuppressWarnings("unchecked")
  private void stubFindAll(Pageable pageable, Course... courses) {
    when(courseRepository.findAll(any(Specification.class), eq(pageable)))
        .thenReturn(new PageImpl<>(List.of(courses), pageable, courses.length));
  }

  private static Course course(Long id, String title, CourseStatus status) {
    Course course = new Course(title, CourseCategory.DEVELOPMENT, status);
    ReflectionTestUtils.setField(course, "id", id);
    return course;
  }

  private static CourseSession session(Course course, Long id, String startsAt, int capacity) {
    OffsetDateTime start = OffsetDateTime.parse(startsAt);
    CourseSession session =
        new CourseSession(
            course, start, start.plusHours(9), "본사 3층 대회의실", capacity, CourseSessionStatus.OPEN);
    ReflectionTestUtils.setField(session, "id", id);
    return session;
  }
}
