package com.example.eduhub.course.api;

import com.example.eduhub.common.config.OpenApiConfig;
import com.example.eduhub.course.api.dto.AdminCourseDetailResponse;
import com.example.eduhub.course.api.dto.AdminCourseResponse;
import com.example.eduhub.course.api.dto.AdminCourseSessionResponse;
import com.example.eduhub.course.api.dto.CloseRequest;
import com.example.eduhub.course.api.dto.CourseCreateRequest;
import com.example.eduhub.course.api.dto.CourseSessionCreateRequest;
import com.example.eduhub.course.api.dto.CourseSessionUpdateRequest;
import com.example.eduhub.course.api.dto.CourseUpdateRequest;
import com.example.eduhub.course.service.CourseAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * FR-03 관리자 과정·회차 API. 권한은 SecurityConfig의 URL 규칙(ADMIN)과 CourseAdminService의 @PreAuthorize 두 겹으로
 * 건다.
 *
 * <p>CSRF 대책: 상태를 바꾸는 POST·PUT은 모두 {@code consumes = application/json}이다. 다른 사이트의 폼
 * 전송(form-urlencoded, multipart, text/plain)은 415로 거절되고, JSON을 보내는 교차 출처 요청은 CORS 사전 요청이 필요한데 CORS를
 * 허용하지 않는다.
 */
@Tag(name = "Admin Course", description = "관리자 과정·회차 관리 (FR-03)")
@SecurityRequirement(name = OpenApiConfig.BASIC_AUTH_SCHEME)
@RestController
@RequestMapping("/api/v1/admin")
public class AdminCourseController {

  private static final String D400 = "요청 값이 올바르지 않음 (code=VALIDATION_FAILED 등)";
  private static final String D401 = "로그인하지 않음 (code=UNAUTHENTICATED)";
  private static final String D403 = "관리자가 아님 (code=FORBIDDEN)";
  private static final String D409_COURSE =
      "충돌 (code=CONCURRENT_MODIFICATION, COURSE_CLOSED, LOCK_TIMEOUT, DATA_CONFLICT)";
  private static final String D409_SESSION =
      "충돌 (code=CONCURRENT_MODIFICATION, SESSION_CLOSED, SESSION_ALREADY_STARTED,"
          + " CAPACITY_BELOW_CONFIRMED, LOCK_TIMEOUT, DATA_CONFLICT)";

  private final CourseAdminService courseAdminService;

  public AdminCourseController(CourseAdminService courseAdminService) {
    this.courseAdminService = courseAdminService;
  }

  @Operation(summary = "과정 등록", description = "과정을 등록한다. 등록하면 바로 운영중(OPEN)이다.")
  @ApiResponse(responseCode = "201", description = "등록 성공. Location 헤더에 관리자 상세 경로")
  @ApiResponse(
      responseCode = "400",
      description = D400,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "401",
      description = D401,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = D403,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "415",
      description = "JSON이 아닌 요청 (code=UNSUPPORTED_MEDIA_TYPE)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @PostMapping(path = "/courses", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<AdminCourseResponse> createCourse(
      @Valid @RequestBody CourseCreateRequest request) {
    AdminCourseResponse created = courseAdminService.createCourse(request);
    return ResponseEntity.created(URI.create("/api/v1/admin/courses/" + created.id()))
        .body(created);
  }

  @Operation(summary = "관리자 과정 상세", description = "과정과 회차를 version과 함께 조회한다.")
  @ApiResponse(responseCode = "200", description = "조회 성공")
  @ApiResponse(
      responseCode = "400",
      description = D400,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "401",
      description = D401,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = D403,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "과정이 없음 (code=COURSE_NOT_FOUND)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @GetMapping("/courses/{courseId}")
  public AdminCourseDetailResponse getCourse(
      @Parameter(description = "과정 ID", example = "1") @PathVariable @Positive Long courseId) {
    return courseAdminService.getCourse(courseId);
  }

  @Operation(summary = "과정 수정", description = "과정명·분류를 수정한다. 종료된 과정은 수정할 수 없다.")
  @ApiResponse(responseCode = "200", description = "수정 성공")
  @ApiResponse(
      responseCode = "400",
      description = D400,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "401",
      description = D401,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = D403,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "과정이 없음 (code=COURSE_NOT_FOUND)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "409",
      description = D409_COURSE,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @PutMapping(path = "/courses/{courseId}", consumes = MediaType.APPLICATION_JSON_VALUE)
  public AdminCourseResponse updateCourse(
      @Parameter(description = "과정 ID", example = "1") @PathVariable @Positive Long courseId,
      @Valid @RequestBody CourseUpdateRequest request) {
    return courseAdminService.updateCourse(courseId, request);
  }

  @Operation(
      summary = "과정 종료",
      description = "과정을 종료하고 그 과정의 운영중 회차도 모두 종료한다. 이미 종료된 과정이면 그대로 200 (재개 없음).")
  @ApiResponse(responseCode = "200", description = "종료 성공 (또는 이미 종료됨)")
  @ApiResponse(
      responseCode = "400",
      description = D400,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "401",
      description = D401,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = D403,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "과정이 없음 (code=COURSE_NOT_FOUND)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "409",
      description = "충돌 (code=CONCURRENT_MODIFICATION, LOCK_TIMEOUT)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @PostMapping(path = "/courses/{courseId}/close", consumes = MediaType.APPLICATION_JSON_VALUE)
  public AdminCourseResponse closeCourse(
      @Parameter(description = "과정 ID", example = "1") @PathVariable @Positive Long courseId,
      @Valid @RequestBody CloseRequest request) {
    return courseAdminService.closeCourse(courseId, request);
  }

  @Operation(
      summary = "회차 등록",
      description = "과정에 회차를 등록한다. 시작 일시는 현재 이후, 종료 일시는 시작 일시 이후여야 한다. 종료된 과정에는 등록할 수 없다.")
  @ApiResponse(responseCode = "201", description = "등록 성공")
  @ApiResponse(
      responseCode = "400",
      description = "요청 값이 올바르지 않음 (code=VALIDATION_FAILED, SESSION_START_IN_PAST)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "401",
      description = D401,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = D403,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "과정이 없음 (code=COURSE_NOT_FOUND)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "409",
      description = D409_COURSE,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @PostMapping(path = "/courses/{courseId}/sessions", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<AdminCourseSessionResponse> createSession(
      @Parameter(description = "과정 ID", example = "1") @PathVariable @Positive Long courseId,
      @Valid @RequestBody CourseSessionCreateRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(courseAdminService.createSession(courseId, request));
  }

  @Operation(summary = "회차 수정", description = "회차의 일정·장소·정원을 수정한다. 종료됐거나 이미 시작한 회차는 수정할 수 없다.")
  @ApiResponse(responseCode = "200", description = "수정 성공")
  @ApiResponse(
      responseCode = "400",
      description = "요청 값이 올바르지 않음 (code=VALIDATION_FAILED, SESSION_START_IN_PAST)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "401",
      description = D401,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = D403,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "회차가 없음 (code=SESSION_NOT_FOUND)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "409",
      description = D409_SESSION,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @PutMapping(path = "/course-sessions/{sessionId}", consumes = MediaType.APPLICATION_JSON_VALUE)
  public AdminCourseSessionResponse updateSession(
      @Parameter(description = "회차 ID", example = "3") @PathVariable @Positive Long sessionId,
      @Valid @RequestBody CourseSessionUpdateRequest request) {
    return courseAdminService.updateSession(sessionId, request);
  }

  @Operation(
      summary = "회차 종료",
      description = "회차를 종료한다. 이미 시작한 회차도 종료할 수 있다. 이미 종료된 회차면 그대로 200 (재개 없음).")
  @ApiResponse(responseCode = "200", description = "종료 성공 (또는 이미 종료됨)")
  @ApiResponse(
      responseCode = "400",
      description = D400,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "401",
      description = D401,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = D403,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "회차가 없음 (code=SESSION_NOT_FOUND)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "409",
      description = "충돌 (code=CONCURRENT_MODIFICATION, LOCK_TIMEOUT)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @PostMapping(
      path = "/course-sessions/{sessionId}/close",
      consumes = MediaType.APPLICATION_JSON_VALUE)
  public AdminCourseSessionResponse closeSession(
      @Parameter(description = "회차 ID", example = "3") @PathVariable @Positive Long sessionId,
      @Valid @RequestBody CloseRequest request) {
    return courseAdminService.closeSession(sessionId, request);
  }
}
