import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  ApiError,
  CompletionResult,
  EnrollmentStatus,
  SessionRoster,
  completeEnrollments,
  fetchRoster,
  formatSeoul,
} from './api';

/**
 * FR-08 관리자 회차 명단 (교재 5회차 Step 16).
 * 확정자(확정·수료)를 골라 수료 처리한다. 이미 수료한 사람은 고를 수 없다. 대기자는 순번만 본다.
 * 처리 결과는 "N명을 수료 처리했습니다." + 처리하지 않은 사람과 사유. 시작 전 회차(409)는 서버가 준 이유를 그대로 보여 준다.
 */
export default function SessionRosterPage() {
  const { sessionId: param } = useParams();
  const sessionId = Number(param);
  const [roster, setRoster] = useState<SessionRoster | null>(null);
  const [selected, setSelected] = useState<Set<number>>(new Set());
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<CompletionResult | null>(null);
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    try {
      setRoster(await fetchRoster(sessionId));
    } catch (e) {
      setError(toMessage(e));
    }
  }, [sessionId]);

  useEffect(() => {
    void load();
  }, [load]);

  if (!Number.isInteger(sessionId) || sessionId <= 0) {
    return (
      <main className="page roster-page">
        <p className="message error">잘못된 회차 주소입니다.</p>
      </main>
    );
  }

  const confirmed = roster?.confirmed ?? [];
  // 이미 수료한 사람은 다시 처리할 수 없으므로 선택 대상에서 뺀다
  const selectable = confirmed.filter((e) => e.status === 'CONFIRMED');
  const allSelected = selectable.length > 0 && selectable.every((e) => selected.has(e.enrollmentId));

  const toggle = (id: number) =>
    setSelected((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });

  const toggleAll = () =>
    setSelected(allSelected ? new Set() : new Set(selectable.map((e) => e.enrollmentId)));

  const complete = async () => {
    const ids = [...selected];
    if (ids.length === 0) return;
    setBusy(true);
    setError(null);
    setResult(null);
    try {
      setResult(await completeEnrollments(sessionId, ids));
      setSelected(new Set());
      await load();
    } catch (e) {
      setError(toMessage(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <main className="roster-page">
      <Link to="/admin/courses" className="roster-back">
        ← 과정 관리로
      </Link>

      {roster && (
        <div className="roster-head">
          <div>
            <h1 className="roster-title">{roster.courseTitle} 명단</h1>
            <p className="roster-meta">
              시작일 {formatSeoul(roster.startsAt).slice(0, 10)} · 장소 {roster.location} · 정원{' '}
              {roster.capacity}명 · 확정 {confirmed.length}명 · 수료 {roster.completedCount}명
            </p>
          </div>
          <span className={`badge ${roster.sessionStatus === 'OPEN' ? 'badge-open' : 'badge-closed'}`}>
            {roster.sessionStatusName}
          </span>
        </div>
      )}

      {error && (
        <p className="message error" role="alert">
          {error}
        </p>
      )}
      {result && (
        <div
          className={`roster-result ${result.failed.length > 0 ? 'warning' : 'success'}`}
          role="status"
        >
          <p>{result.completed.length}명을 수료 처리했습니다.</p>
          {result.failed.map((f) => (
            <p key={f.enrollmentId} className="roster-result-failed">
              처리하지 않음: {f.userName ? `${f.userName} (${f.userId})` : `신청 ${f.enrollmentId}`} — {f.reason}
            </p>
          ))}
        </div>
      )}

      {roster && (
        <>
          <section className="roster-section">
            <div className="roster-section-head">
            <h2>
              확정자 <span className="roster-count">{confirmed.length}</span>
            </h2>
            <div className="roster-actions">
              <button
                type="button"
                className="roster-btn complete"
                disabled={busy || selected.size === 0}
                onClick={() => void complete()}
              >
                선택한 {selected.size}명 수료 처리
              </button>
            </div>
            </div>
            <div className="roster-card">
            <table className="roster-table">
              <thead>
                <tr>
                  <th className="check">
                    <input
                      type="checkbox"
                      aria-label="확정자 전체 선택"
                      checked={allSelected}
                      disabled={selectable.length === 0}
                      onChange={toggleAll}
                    />
                  </th>
                  <th>이름</th>
                  <th>사번</th>
                  <th>부서</th>
                  <th>상태</th>
                </tr>
              </thead>
              <tbody>
                {confirmed.map((e) => (
                  <tr key={e.enrollmentId}>
                    <td className="check">
                      <input
                        type="checkbox"
                        aria-label={`${e.userName} 선택`}
                        checked={selected.has(e.enrollmentId)}
                        disabled={e.status !== 'CONFIRMED'}
                        title={e.status === 'COMPLETED' ? '이미 수료 처리됨' : undefined}
                        onChange={() => toggle(e.enrollmentId)}
                      />
                    </td>
                    <td>{e.userName}</td>
                    <td>{e.userId}</td>
                    <td>{e.department ?? '-'}</td>
                    <td>
                      <EnrollmentBadge status={e.status} label={e.statusName} />
                    </td>
                  </tr>
                ))}
                {confirmed.length === 0 && (
                  <tr>
                    <td colSpan={5} className="empty">
                      확정자가 없습니다.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
            </div>
          </section>

          <section className="roster-section">
            <div className="roster-section-head">
              <h2>
                대기자 <span className="roster-count">{roster.waiting.length}</span>
              </h2>
            </div>
            {roster.waiting.length === 0 ? (
              <div className="roster-card roster-empty">대기자가 없습니다.</div>
            ) : (
              <div className="roster-card">
              <table className="roster-table">
                <thead>
                  <tr>
                    <th className="check">순번</th>
                    <th>이름</th>
                    <th>사번</th>
                    <th>부서</th>
                    <th>신청일시</th>
                  </tr>
                </thead>
                <tbody>
                  {roster.waiting.map((e) => (
                    <tr key={e.enrollmentId}>
                      <td className="check">{e.waitingNumber}</td>
                      <td>{e.userName}</td>
                      <td>{e.userId}</td>
                      <td>{e.department ?? '-'}</td>
                      <td>{formatSeoul(e.enrolledAt).slice(0, 16)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
              </div>
            )}
          </section>
        </>
      )}
    </main>
  );
}

function EnrollmentBadge({ status, label }: { status: EnrollmentStatus; label: string }) {
  return <span className={`badge enroll-${status.toLowerCase().replace('_', '-')}`}>{label}</span>;
}

function toMessage(e: unknown): string {
  if (e instanceof ApiError) {
    if (e.status === 401) return '로그인이 필요합니다. 브라우저 로그인 창에서 관리자 계정으로 로그인하세요.';
    if (e.status === 403) return '관리자만 볼 수 있습니다.';
    // 409(시작 전 회차 등)는 서버가 준 이유를 그대로 보여 준다
    return e.message;
  }
  return e instanceof Error ? e.message : String(e);
}
