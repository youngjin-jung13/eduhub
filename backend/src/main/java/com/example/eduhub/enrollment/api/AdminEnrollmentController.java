package com.example.eduhub.enrollment.api;

import com.example.eduhub.common.config.OpenApiConfig;
import com.example.eduhub.enrollment.api.dto.CompletionRequest;
import com.example.eduhub.enrollment.api.dto.CompletionResultResponse;
import com.example.eduhub.enrollment.api.dto.SessionRosterResponse;
import com.example.eduhub.enrollment.service.EnrollmentAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * FR-08 관리자 회차 명단·수료 처리 API. 권한은 SecurityConfig의 URL 규칙(ADMIN)과
 * EnrollmentAdminService의 @PreAuthorize 두 겹으로 건다.
 *
 * <p>CSRF 대책: 상태를 바꾸는 POST는 모두 {@code consumes = application/json}이다 (SecurityConfig 설명 참고).
 */
@Tag(name = "Admin Enrollment", description = "관리자 회차 명단·수료 처리 (FR-08)")
@SecurityRequirement(name = OpenApiConfig.BASIC_AUTH_SCHEME)
@RestController
@RequestMapping("/api/v1/admin/course-sessions/{sessionId}")
public class AdminEnrollmentController {

  private static final String D400 = "요청 값이 올바르지 않음 (code=VALIDATION_FAILED)";
  private static final String D401 = "로그인하지 않음 (code=UNAUTHENTICATED)";
  private static final String D403 = "관리자가 아님 (code=FORBIDDEN)";
  private static final String D404 = "회차가 없음 (code=SESSION_NOT_FOUND)";

  private final EnrollmentAdminService enrollmentAdminService;

  public AdminEnrollmentController(EnrollmentAdminService enrollmentAdminService) {
    this.enrollmentAdminService = enrollmentAdminService;
  }

  @Operation(
      summary = "회차 명단 조회",
      description = "회차의 확정자(확정·수료, 신청 순)와 대기자(대기 순번 순)를 사번·이름과 함께 조회한다.")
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
      description = D404,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @GetMapping("/roster")
  public SessionRosterResponse getRoster(
      @Parameter(description = "회차 ID", example = "3") @PathVariable @Positive Long sessionId) {
    return enrollmentAdminService.getRoster(sessionId);
  }

  @Operation(
      summary = "수료 처리",
      description =
          "선택한 신청 중 확정(CONFIRMED)만 수료로 바꾼다. 대기·취소·이미 수료·이 회차 신청이 아닌 것은 처리하지 않고 사유를 돌려준다 (되는 사람만"
              + " 처리). 회차 시작일 전이면 409.")
  @ApiResponse(responseCode = "200", description = "처리 결과 (completed, failed)")
  @ApiResponse(
      responseCode = "400",
      description = "빈 목록 등 요청 값이 올바르지 않음 (code=VALIDATION_FAILED)",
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
      description = D404,
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "409",
      description = "회차 시작일 전 (code=SESSION_NOT_STARTED)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "415",
      description = "JSON이 아닌 요청 (code=UNSUPPORTED_MEDIA_TYPE)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @PostMapping(path = "/completions", consumes = MediaType.APPLICATION_JSON_VALUE)
  public CompletionResultResponse complete(
      @Parameter(description = "회차 ID", example = "3") @PathVariable @Positive Long sessionId,
      @Valid @RequestBody CompletionRequest request) {
    return enrollmentAdminService.complete(sessionId, request.enrollmentIds());
  }
}
