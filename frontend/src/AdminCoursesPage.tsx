import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AdminCourseDetail,
  AdminCourseSession,
  ApiError,
  Course,
  CourseCategory,
  CourseStatus,
  PageResponse,
  SessionInput,
  closeCourse,
  closeSession,
  createCourse,
  createSession,
  fetchAdminCourse,
  fetchCourses,
  formatSeoul,
  isoToSeoulLocal,
  seoulLocalToIso,
  updateCourse,
  updateSession,
} from './api';

const CATEGORY_OPTIONS: { value: CourseCategory; label: string }[] = [
  { value: 'DEVELOPMENT', label: '개발' },
  { value: 'LEADERSHIP', label: '리더십' },
  { value: 'DATA', label: '데이터' },
];

const STATUS_OPTIONS: { value: CourseStatus | ''; label: string }[] = [
  { value: '', label: '전체' },
  { value: 'OPEN', label: '운영중' },
  { value: 'CLOSED', label: '종료' },
];

const PAGE_SIZE = 20;

/** 화면에 보여 줄 오류. 서버 ProblemDetail의 detail·code를 그대로 쓴다. */
type ShownError = { message: string; code?: string } | null;

function toShownError(e: unknown): ShownError {
  if (e instanceof ApiError) {
    if (e.status === 401) {
      return { message: '로그인이 필요합니다. 브라우저 로그인 창에서 관리자 계정으로 로그인하세요.', code: e.code };
    }
    if (e.status === 403) {
      return {
        message:
          `${e.message} 다른 계정으로 로그인하려면 브라우저를 모두 닫았다가 다시 여세요 ` +
          '(임시 HTTP Basic 인증은 브라우저가 로그인 정보를 기억합니다).',
        code: e.code,
      };
    }
    return { message: e.message, code: e.code };
  }
  return { message: e instanceof Error ? e.message : String(e) };
}

function ErrorMessage({ error, onReload }: { error: ShownError; onReload?: () => void }) {
  if (!error) return null;
  if (error.code === 'CONCURRENT_MODIFICATION') {
    return (
      <p className="message error" role="alert">
        다른 관리자가 먼저 수정했습니다.{' '}
        {onReload && (
          <button type="button" className="link-button" onClick={onReload}>
            다시 불러오기
          </button>
        )}
      </p>
    );
  }
  return (
    <p className="message error" role="alert">
      {error.message}
      {error.code && <span className="error-code"> ({error.code})</span>}
    </p>
  );
}

function StatusBadge({ status, label }: { status: CourseStatus; label: string }) {
  return <span className={`badge ${status === 'OPEN' ? 'badge-open' : 'badge-closed'}`}>{label}</span>;
}

export default function AdminCoursesPage() {
  // ---- 목록 (FR-01 공개 목록 API) ----
  const [keyword, setKeyword] = useState('');
  const [status, setStatus] = useState<CourseStatus | ''>('');
  const [query, setQuery] = useState({ keyword: '', status: '' as CourseStatus | '', page: 0 });
  const [listVersion, setListVersion] = useState(0);
  const [data, setData] = useState<PageResponse<Course> | null>(null);
  const [loading, setLoading] = useState(false);
  const [listError, setListError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setListError(null);
    fetchCourses({ ...query, size: PAGE_SIZE, pinned: true })
      .then((res) => !cancelled && setData(res))
      .catch((e: Error) => !cancelled && setListError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [query, listVersion]);

  const reloadList = () => setListVersion((v) => v + 1);

  const onSearch = (e: FormEvent) => {
    e.preventDefault();
    setQuery({ keyword, status, page: 0 });
  };

  const goToPage = (page: number) => setQuery((q) => ({ ...q, page }));

  // ---- 과정 등록 ----
  const [showCreate, setShowCreate] = useState(false);
  const [selectedId, setSelectedId] = useState<number | null>(null);

  const onCreated = (id: number) => {
    setShowCreate(false);
    reloadList();
    setSelectedId(id);
  };

  return (
    <main className="page">
      <div className="page-header">
        <h1>과정 관리</h1>
        <div className="header-actions">
          <Link to="/" className="back-link">
            교육과정 목록으로
          </Link>
          <button type="button" className="primary" onClick={() => setShowCreate((v) => !v)}>
            과정 등록
          </button>
        </div>
      </div>

      {showCreate && <CourseCreateForm onCreated={onCreated} onCancel={() => setShowCreate(false)} />}

      <form className="search" onSubmit={onSearch}>
        <input
          type="text"
          placeholder="과정명 검색"
          aria-label="과정명 검색"
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
        />
        <select
          aria-label="상태"
          value={status}
          onChange={(e) => setStatus(e.target.value as CourseStatus | '')}
        >
          {STATUS_OPTIONS.map((o) => (
            <option key={o.value} value={o.value}>
              {o.label}
            </option>
          ))}
        </select>
        <button type="submit">검색</button>
      </form>

      {listError && <p className="message error">{listError}</p>}

      <table className="courses">
        <thead>
          <tr>
            <th>과정명</th>
            <th>분류</th>
            <th>상태</th>
          </tr>
        </thead>
        <tbody>
          {data?.content.map((c) => (
            <tr key={c.id} className={c.id === selectedId ? 'selected' : undefined}>
              <td>
                <button type="button" className="link-button" onClick={() => setSelectedId(c.id)}>
                  {c.title}
                </button>
              </td>
              <td>{c.categoryName}</td>
              <td>
                <StatusBadge status={c.status} label={c.statusName} />
              </td>
            </tr>
          ))}
          {!loading && data?.content.length === 0 && (
            <tr>
              <td colSpan={3} className="empty">
                검색 결과가 없습니다.
              </td>
            </tr>
          )}
        </tbody>
      </table>

      {data && data.totalPages > 1 && (
        <nav className="pagination" aria-label="페이지">
          <button disabled={data.page === 0} onClick={() => goToPage(data.page - 1)}>
            이전
          </button>
          {Array.from({ length: data.totalPages }, (_, i) => (
            <button key={i} className={i === data.page ? 'current' : ''} onClick={() => goToPage(i)}>
              {i + 1}
            </button>
          ))}
          <button disabled={data.page >= data.totalPages - 1} onClick={() => goToPage(data.page + 1)}>
            다음
          </button>
        </nav>
      )}

      {data && <p className="message">전체 {data.totalElements}건</p>}

      {selectedId !== null && (
        <CourseDetailPanel key={selectedId} courseId={selectedId} onChanged={reloadList} />
      )}
    </main>
  );
}

// ---- 과정 등록 폼 ----

function CourseCreateForm({
  onCreated,
  onCancel,
}: {
  onCreated: (id: number) => void;
  onCancel: () => void;
}) {
  const [title, setTitle] = useState('');
  const [category, setCategory] = useState<CourseCategory>('DEVELOPMENT');
  const [error, setError] = useState<ShownError>(null);
  const [busy, setBusy] = useState(false);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const created = await createCourse({ title, category });
      onCreated(created.id);
    } catch (err) {
      setError(toShownError(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="panel admin-form" onSubmit={onSubmit} aria-label="과정 등록">
      <h2>과정 등록</h2>
      <label>
        과정명
        <input value={title} onChange={(e) => setTitle(e.target.value)} maxLength={200} required />
      </label>
      <label>
        분류
        <select value={category} onChange={(e) => setCategory(e.target.value as CourseCategory)}>
          {CATEGORY_OPTIONS.map((o) => (
            <option key={o.value} value={o.value}>
              {o.label}
            </option>
          ))}
        </select>
      </label>
      <div className="form-actions">
        <button type="submit" className="primary" disabled={busy}>
          등록
        </button>
        <button type="button" onClick={onCancel} disabled={busy}>
          취소
        </button>
      </div>
      <ErrorMessage error={error} />
    </form>
  );
}

// ---- 과정 상세 (관리자) ----

function CourseDetailPanel({ courseId, onChanged }: { courseId: number; onChanged: () => void }) {
  const [detail, setDetail] = useState<AdminCourseDetail | null>(null);
  const [title, setTitle] = useState('');
  const [category, setCategory] = useState<CourseCategory>('DEVELOPMENT');
  const [error, setError] = useState<ShownError>(null);
  const [busy, setBusy] = useState(false);
  const [editingSessionId, setEditingSessionId] = useState<number | null>(null);

  const load = useCallback(async () => {
    setError(null);
    try {
      const loaded = await fetchAdminCourse(courseId);
      setDetail(loaded);
      setTitle(loaded.title);
      setCategory(loaded.category);
      setEditingSessionId(null);
    } catch (err) {
      setError(toShownError(err));
    }
  }, [courseId]);

  useEffect(() => {
    void load();
  }, [load]);

  /** 쓰기 요청 후 상세와 목록을 다시 읽는다. */
  const run = async (action: () => Promise<unknown>): Promise<boolean> => {
    setBusy(true);
    setError(null);
    try {
      await action();
    } catch (err) {
      setError(toShownError(err));
      setBusy(false);
      return false;
    }
    await load();
    onChanged();
    setBusy(false);
    return true;
  };

  const reload = () => {
    void load();
    onChanged();
  };

  if (!detail) {
    return (
      <section className="panel">
        {error ? <ErrorMessage error={error} onReload={reload} /> : <p className="message">불러오는 중…</p>}
      </section>
    );
  }

  const closed = detail.status === 'CLOSED';

  const onSaveCourse = (e: FormEvent) => {
    e.preventDefault();
    void run(() => updateCourse(detail.id, { title, category, version: detail.version }));
  };

  const onCloseCourse = () => {
    if (!window.confirm(`'${detail.title}' 과정을 종료할까요?\n운영중인 회차도 모두 종료되며 다시 열 수 없습니다.`)) return;
    void run(() => closeCourse(detail.id, detail.version));
  };

  return (
    <section className="panel" aria-label="과정 상세">
      <div className="panel-header">
        <h2>
          {detail.title} <StatusBadge status={detail.status} label={detail.statusName} />
        </h2>
        <span className="muted">version {detail.version}</span>
      </div>

      <ErrorMessage error={error} onReload={reload} />

      <form className="admin-form inline" onSubmit={onSaveCourse} aria-label="과정 수정">
        <label>
          과정명
          <input
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            maxLength={200}
            required
            disabled={closed || busy}
          />
        </label>
        <label>
          분류
          <select
            value={category}
            onChange={(e) => setCategory(e.target.value as CourseCategory)}
            disabled={closed || busy}
          >
            {CATEGORY_OPTIONS.map((o) => (
              <option key={o.value} value={o.value}>
                {o.label}
              </option>
            ))}
          </select>
        </label>
        <div className="form-actions">
          <button type="submit" className="primary" disabled={closed || busy}>
            저장
          </button>
          <button type="button" className="danger" onClick={onCloseCourse} disabled={closed || busy}>
            과정 종료
          </button>
        </div>
      </form>
      {closed && <p className="message">종료된 과정은 수정하거나 회차를 추가할 수 없습니다.</p>}

      <h3>회차</h3>
      <table className="sessions">
        <thead>
          <tr>
            <th>시작</th>
            <th>종료</th>
            <th>장소</th>
            <th>정원</th>
            <th>남은 자리</th>
            <th>상태</th>
            <th>작업</th>
          </tr>
        </thead>
        <tbody>
          {detail.sessions.map((s) =>
            editingSessionId === s.id ? (
              <tr key={s.id}>
                <td colSpan={7}>
                  <SessionForm
                    initial={s}
                    submitLabel="수정 저장"
                    busy={busy}
                    onSubmit={(input) => run(() => updateSession(s.id, { ...input, version: s.version }))}
                    onCancel={() => setEditingSessionId(null)}
                  />
                </td>
              </tr>
            ) : (
              <SessionRow
                key={s.id}
                session={s}
                busy={busy}
                onEdit={() => setEditingSessionId(s.id)}
                onClose={() => {
                  if (!window.confirm('이 회차를 종료할까요? 다시 열 수 없습니다.')) return;
                  void run(() => closeSession(s.id, s.version));
                }}
              />
            ),
          )}
          {detail.sessions.length === 0 && (
            <tr>
              <td colSpan={7} className="empty">
                등록된 회차가 없습니다.
              </td>
            </tr>
          )}
        </tbody>
      </table>

      {!closed && (
        <div className="sub-panel">
          <h3>회차 등록</h3>
          <SessionForm
            submitLabel="회차 등록"
            busy={busy}
            resetOnSubmit
            onSubmit={(input) => run(() => createSession(detail.id, input))}
          />
        </div>
      )}
    </section>
  );
}

function SessionRow({
  session,
  busy,
  onEdit,
  onClose,
}: {
  session: AdminCourseSession;
  busy: boolean;
  onEdit: () => void;
  onClose: () => void;
}) {
  const closed = session.status === 'CLOSED';
  // 이미 시작한 회차는 수정할 수 없다 (서버도 409로 거절). 종료는 할 수 있다.
  const started = new Date(session.startsAt).getTime() <= Date.now();
  return (
    <tr>
      <td>{formatSeoul(session.startsAt)}</td>
      <td>{formatSeoul(session.endsAt)}</td>
      <td>{session.location}</td>
      <td>{session.capacity}</td>
      <td>{session.remainingSeats}</td>
      <td>
        <StatusBadge status={session.status} label={session.statusName} />
      </td>
      <td className="actions">
        <button
          type="button"
          onClick={onEdit}
          disabled={closed || started || busy}
          title={started && !closed ? '이미 시작한 회차는 수정할 수 없습니다' : undefined}
        >
          수정
        </button>
        <button type="button" className="danger" onClick={onClose} disabled={closed || busy}>
          종료
        </button>
        <Link to={`/admin/sessions/${session.id}/roster`} className="roster-link">
          명단
        </Link>
      </td>
    </tr>
  );
}

/** 회차 입력 폼. datetime-local 값은 서울 시간으로 보고 +09:00을 붙여 보낸다. */
function SessionForm({
  initial,
  submitLabel,
  busy,
  resetOnSubmit,
  onSubmit,
  onCancel,
}: {
  initial?: AdminCourseSession;
  submitLabel: string;
  busy: boolean;
  resetOnSubmit?: boolean;
  /** 성공하면 true. */
  onSubmit: (input: SessionInput) => Promise<boolean>;
  onCancel?: () => void;
}) {
  const [startsAt, setStartsAt] = useState(initial ? isoToSeoulLocal(initial.startsAt) : '');
  const [endsAt, setEndsAt] = useState(initial ? isoToSeoulLocal(initial.endsAt) : '');
  const [location, setLocation] = useState(initial?.location ?? '');
  const [capacity, setCapacity] = useState(initial ? String(initial.capacity) : '');

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    const ok = await onSubmit({
      startsAt: seoulLocalToIso(startsAt),
      endsAt: seoulLocalToIso(endsAt),
      location,
      capacity: Number(capacity),
    });
    if (ok && resetOnSubmit) {
      setStartsAt('');
      setEndsAt('');
      setLocation('');
      setCapacity('');
    }
  };

  return (
    <form className="admin-form inline" onSubmit={handleSubmit} aria-label={submitLabel}>
      <label>
        시작 (서울)
        <input
          type="datetime-local"
          step={1}
          value={startsAt}
          onChange={(e) => setStartsAt(e.target.value)}
          required
        />
      </label>
      <label>
        종료 (서울)
        <input
          type="datetime-local"
          step={1}
          value={endsAt}
          onChange={(e) => setEndsAt(e.target.value)}
          required
        />
      </label>
      <label>
        장소
        <input value={location} onChange={(e) => setLocation(e.target.value)} maxLength={200} required />
      </label>
      <label>
        정원
        <input
          type="number"
          min={1}
          step={1}
          value={capacity}
          onChange={(e) => setCapacity(e.target.value)}
          required
        />
      </label>
      <div className="form-actions">
        <button type="submit" className="primary" disabled={busy}>
          {submitLabel}
        </button>
        {onCancel && (
          <button type="button" onClick={onCancel} disabled={busy}>
            취소
          </button>
        )}
      </div>
    </form>
  );
}
