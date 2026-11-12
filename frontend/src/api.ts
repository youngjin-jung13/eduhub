export type CourseCategory = 'DEVELOPMENT' | 'LEADERSHIP' | 'DATA';
export type CourseStatus = 'OPEN' | 'CLOSED';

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
  page?: number;
  size?: number;
}

export async function fetchCourses(query: CourseQuery): Promise<PageResponse<Course>> {
  const params = new URLSearchParams();
  if (query.keyword?.trim()) params.set('keyword', query.keyword.trim());
  if (query.category) params.set('category', query.category);
  params.set('page', String(query.page ?? 0));
  params.set('size', String(query.size ?? 10));

  const res = await fetch(`/api/v1/courses?${params}`);
  if (!res.ok) throw new Error(`과정 목록을 불러오지 못했습니다 (HTTP ${res.status})`);
  return res.json();
}
