import { FormEvent, useEffect, useState } from 'react';
import { Course, CourseCategory, PageResponse, fetchCourses } from './api';

const CATEGORY_OPTIONS: { value: CourseCategory | ''; label: string }[] = [
  { value: '', label: '전체' },
  { value: 'DEVELOPMENT', label: '개발' },
  { value: 'LEADERSHIP', label: '리더십' },
  { value: 'DATA', label: '데이터' },
];

const PAGE_SIZE = 10;

export default function CoursePage() {
  const [keyword, setKeyword] = useState('');
  const [category, setCategory] = useState<CourseCategory | ''>('');
  const [query, setQuery] = useState({ keyword: '', category: '' as CourseCategory | '', page: 0 });
  const [data, setData] = useState<PageResponse<Course> | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    fetchCourses({ ...query, size: PAGE_SIZE })
      .then((res) => !cancelled && setData(res))
      .catch((e: Error) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [query]);

  const onSearch = (e: FormEvent) => {
    e.preventDefault();
    setQuery({ keyword, category, page: 0 });
  };

  const goToPage = (page: number) => setQuery((q) => ({ ...q, page }));

  return (
    <main className="page">
      <h1>교육과정</h1>

      <form className="search" onSubmit={onSearch}>
        <input
          type="text"
          placeholder="과정명 검색"
          aria-label="과정명 검색"
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
        />
        <select
          aria-label="분류"
          value={category}
          onChange={(e) => setCategory(e.target.value as CourseCategory | '')}
        >
          {CATEGORY_OPTIONS.map((o) => (
            <option key={o.value} value={o.value}>
              {o.label}
            </option>
          ))}
        </select>
        <button type="submit">검색</button>
      </form>

      {error && <p className="message error">{error}</p>}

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
            <tr key={c.id}>
              <td>{c.title}</td>
              <td>{c.categoryName}</td>
              <td>
                <span className={`badge ${c.status === 'OPEN' ? 'badge-open' : 'badge-closed'}`}>
                  {c.statusName}
                </span>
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
            <button
              key={i}
              className={i === data.page ? 'current' : ''}
              onClick={() => goToPage(i)}
            >
              {i + 1}
            </button>
          ))}
          <button
            disabled={data.page >= data.totalPages - 1}
            onClick={() => goToPage(data.page + 1)}
          >
            다음
          </button>
        </nav>
      )}

      {data && <p className="message">전체 {data.totalElements}건</p>}
    </main>
  );
}
