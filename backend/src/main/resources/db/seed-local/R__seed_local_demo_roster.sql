-- 로컬 데모·화면 캡처용 FR-08 명단 예시 (local 프로필 전용). test 프로필·dev·운영 DB에는 적용되지 않는다.
-- 과정 1건 + 회차 2건. 같은 키가 있으면 건너뛴다. ID는 넣지 않는다.
--   ① 이미 시작한 회차(2020-11-27): 확정 2명·수료 1명, 대기자 없음 → 수료 처리가 된다
--   ② 시작 전 회차(2099-12-15): 확정 1명 → 수료 처리하면 409 (D-04)
insert into course (title, category, status)
select '[FR-08 확인] 수료 처리 실습 과정', 'DEVELOPMENT', 'OPEN'
where not exists (select 1 from course where title = '[FR-08 확인] 수료 처리 실습 과정');

insert into course_session (course_id, starts_at, ends_at, location, capacity, status)
select c.id, v.starts_at, v.ends_at, v.location, v.capacity, 'OPEN'
from course c
cross join (values
    (timestamp with time zone '2020-11-27 09:00:00+09:00', timestamp with time zone '2020-11-27 18:00:00+09:00', '본사 2층 교육장', 3),
    (timestamp with time zone '2099-12-15 09:00:00+09:00', timestamp with time zone '2099-12-15 18:00:00+09:00', '본사 3층 대회의실', 10)
) as v (starts_at, ends_at, location, capacity)
where c.title = '[FR-08 확인] 수료 처리 실습 과정'
  and not exists (
      select 1 from course_session s where s.course_id = c.id and s.starts_at = v.starts_at);

insert into enrollment (session_id, user_id, user_name, department, status, created_at, updated_at)
select s.id, v.user_id, v.user_name, v.department, v.status, v.created_at, v.created_at
from course_session s
join course c on c.id = s.course_id
join (values
    (timestamp with time zone '2020-11-27 09:00:00+09:00', 'E1001', '김사원', '개발1팀', 'CONFIRMED', timestamp with time zone '2020-11-01 09:00:00+09:00'),
    (timestamp with time zone '2020-11-27 09:00:00+09:00', 'E1002', '이사원', '개발2팀', 'COMPLETED', timestamp with time zone '2020-11-01 09:05:00+09:00'),
    (timestamp with time zone '2020-11-27 09:00:00+09:00', 'E1003', '최사원', '개발1팀', 'CONFIRMED', timestamp with time zone '2020-11-01 09:10:00+09:00'),
    (timestamp with time zone '2099-12-15 09:00:00+09:00', 'E1001', '김사원', '개발1팀', 'CONFIRMED', timestamp with time zone '2099-11-01 09:00:00+09:00')
) as v (session_starts_at, user_id, user_name, department, status, created_at)
  on s.starts_at = v.session_starts_at
where c.title = '[FR-08 확인] 수료 처리 실습 과정'
  and not exists (
      select 1 from enrollment e where e.session_id = s.id and e.user_id = v.user_id);
