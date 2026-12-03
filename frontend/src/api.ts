export type CourseCategory = 'DEVELOPMENT' | 'LEADERSHIP' | 'DATA';
export type CourseStatus = 'OPEN' | 'CLOSED';
export type CourseSessionStatus = 'OPEN' | 'CLOSED';

export interface Course {
  id: number;
  title: string;
  category: CourseCategory;
  categoryName: string;
  status: CourseStatus;
  statusName: string;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface CourseQuery {
  keyword?: string;
  category?: CourseCategory | '';
  status?: CourseStatus | '';
  page?: number;
  size?: number;
  /** 관리자 목록 전용: 서버 설정의 고정 과정을 먼저 정렬한다. `/` 화면은 보내지 않는다. */
  pinned?: boolean;
}

export async function fetchCourses(query: CourseQuery): Promise<PageResponse<Course>> {
  const params = new URLSearchParams();
  if (query.keyword?.trim()) params.set('keyword', query.keyword.trim());
  if (query.category) params.set('category', query.category);
  if (query.status) params.set('status', query.status);
  params.set('page', String(query.page ?? 0));
  params.set('size', String(query.size ?? 10));
  if (query.pinned) params.set('pinned', 'true');

  const res = await fetch(`/api/v1/courses?${params}`);
  if (!res.ok) throw new Error(`과정 목록을 불러오지 못했습니다 (HTTP ${res.status})`);
  return res.json();
}

// ---- 관리자 API (FR-03) ----
// 인증은 임시 HTTP Basic이다. 401이면 브라우저가 자체 로그인 창을 띄운다.
// 자격 증명을 코드나 localStorage에 저장하지 않는다.

export interface AdminCourse extends Course {
  version: number;
}

export interface AdminCourseSession {
  id: number;
  courseId: number;
  /** ISO-8601, Asia/Seoul(+09:00) */
  startsAt: string;
  endsAt: string;
  location: string;
  capacity: number;
  remainingSeats: number;
  status: CourseSessionStatus;
  statusName: string;
  version: number;
}

export interface AdminCourseDetail extends AdminCourse {
  sessions: AdminCourseSession[];
}

export interface CourseInput {
  title: string;
  category: CourseCategory;
}

export interface SessionInput {
  /** 오프셋을 포함한 ISO-8601 (예: 2099-03-02T09:00:00+09:00) */
  startsAt: string;
  endsAt: string;
  location: string;
  capacity: number;
}

/** 서버 ProblemDetail(+code)을 담은 오류. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string | undefined,
    message: string,
  ) {
    super(message);
    this.name = 'ApiError';
  }
}

async function adminRequest<T>(method: string, url: string, body?: unknown): Promise<T> {
  const res = await fetch(url, {
    method,
    credentials: 'same-origin',
    headers: {
      Accept: 'application/json, application/problem+json',
      ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
    },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  if (!res.ok) throw await toApiError(res);
  return res.json() as Promise<T>;
}

async function toApiError(res: Response): Promise<ApiError> {
  let code: string | undefined;
  let detail: string | undefined;
  try {
    const problem = (await res.json()) as { code?: string; detail?: string };
    code = problem.code;
    detail = problem.detail;
  } catch {
    // 본문이 JSON이 아니면 상태 코드만 쓴다.
  }
  return new ApiError(res.status, code, detail ?? `요청을 처리하지 못했습니다 (HTTP ${res.status})`);
}

export function createCourse(input: CourseInput): Promise<AdminCourse> {
  return adminRequest('POST', '/api/v1/admin/courses', input);
}

export function fetchAdminCourse(courseId: number): Promise<AdminCourseDetail> {
  return adminRequest('GET', `/api/v1/admin/courses/${courseId}`);
}

export function updateCourse(
  courseId: number,
  input: CourseInput & { version: number },
): Promise<AdminCourse> {
  return adminRequest('PUT', `/api/v1/admin/courses/${courseId}`, input);
}

export function closeCourse(courseId: number, version: number): Promise<AdminCourse> {
  return adminRequest('POST', `/api/v1/admin/courses/${courseId}/close`, { version });
}

export function createSession(courseId: number, input: SessionInput): Promise<AdminCourseSession> {
  return adminRequest('POST', `/api/v1/admin/courses/${courseId}/sessions`, input);
}

export function updateSession(
  sessionId: number,
  input: SessionInput & { version: number },
): Promise<AdminCourseSession> {
  return adminRequest('PUT', `/api/v1/admin/course-sessions/${sessionId}`, input);
}

export function closeSession(sessionId: number, version: number): Promise<AdminCourseSession> {
  return adminRequest('POST', `/api/v1/admin/course-sessions/${sessionId}/close`, { version });
}

// ---- 관리자 회차 명단·수료 처리 (FR-08) ----

export type EnrollmentStatus = 'CONFIRMED' | 'WAITING' | 'CANCELLED' | 'COMPLETED';

export interface RosterEntry {
  enrollmentId: number;
  userId: string;
  userName: string;
  department: string | null;
  status: EnrollmentStatus;
  statusName: string;
  /** 대기자만, 1부터 */
  waitingNumber: number | null;
  enrolledAt: string;
}

export interface SessionRoster {
  sessionId: number;
  courseId: number;
  courseTitle: string;
  startsAt: string;
  endsAt: string;
  location: string;
  capacity: number;
  sessionStatus: CourseSessionStatus;
  sessionStatusName: string;
  completedCount: number;
  confirmed: RosterEntry[];
  waiting: RosterEntry[];
}

export function fetchRoster(sessionId: number): Promise<SessionRoster> {
  return adminRequest('GET', `/api/v1/admin/course-sessions/${sessionId}/roster`);
}

/** 수료 처리 결과: 되는 사람만 처리하고, 안 된 사람은 사유와 함께 돌려준다. */
export interface CompletionResult {
  completed: number[];
  failed: { enrollmentId: number; userId: string | null; userName: string | null; reason: string }[];
}

export function completeEnrollments(sessionId: number, enrollmentIds: number[]): Promise<CompletionResult> {
  return adminRequest('POST', `/api/v1/admin/course-sessions/${sessionId}/completions`, { enrollmentIds });
}

// ---- 일시 변환 (서비스 기준 시간대 Asia/Seoul, 일광 절약 시간 없음 = 항상 +09:00) ----

const SEOUL_OFFSET_MS = 9 * 60 * 60 * 1000;

/**
 * datetime-local 값을 서울 시간으로 보고 +09:00을 붙인다. 초를 그대로 보존한다.
 * 입력은 YYYY-MM-DDTHH:mm(초가 0이면 브라우저가 생략) 또는 YYYY-MM-DDTHH:mm:ss.
 */
export function seoulLocalToIso(local: string): string {
  const withSeconds = local.length === 16 ? `${local}:00` : local.slice(0, 19);
  return `${withSeconds}+09:00`;
}

/** ISO 일시를 서울 시간 datetime-local 값(YYYY-MM-DDTHH:mm:ss, step=1 입력용)으로 바꾼다. 초를 보존한다. */
export function isoToSeoulLocal(iso: string): string {
  return new Date(new Date(iso).getTime() + SEOUL_OFFSET_MS).toISOString().slice(0, 19);
}

/** 화면 표시용: YYYY-MM-DD HH:mm:ss (서울 시간). */
export function formatSeoul(iso: string): string {
  return isoToSeoulLocal(iso).replace('T', ' ');
}
