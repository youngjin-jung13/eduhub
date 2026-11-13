-- 로컬 실행·테스트용 회차 예시 데이터 (local, test 프로필에서만 적용. 메모리 DB 전용)
-- 반복 마이그레이션이므로 영구 DB에 db/seed를 켜면 내용이 바뀔 때마다 중복 삽입된다. 영구 DB에는 쓰지 않는다.
-- 규칙: id·version은 넣지 않는다. course_id는 과정명으로 조회한다.
--       지난 회차는 2020년, 다가오는 회차는 2099년으로 잡아 시간이 지나도 의미가 바뀌지 않게 한다.
insert into course_session (course_id, starts_at, ends_at, location, capacity, status) values
    -- 클린 아키텍처: 회차 여러 개 (삽입 순서와 다른 정렬 확인) + 지난 회차(종료)
    ((select id from course where title = '클린 아키텍처'),
        '2099-04-06 09:00:00+09:00', '2099-04-06 18:00:00+09:00', '본사 3층 대회의실', 20, 'OPEN'),
    ((select id from course where title = '클린 아키텍처'),
        '2099-03-02 09:00:00+09:00', '2099-03-02 18:00:00+09:00', '본사 3층 대회의실', 30, 'OPEN'),
    ((select id from course where title = '클린 아키텍처'),
        '2020-03-02 09:00:00+09:00', '2020-03-02 18:00:00+09:00', '본사 2층 세미나실', 25, 'CLOSED'),
    -- Kotlin 입문: 정원 1 회차 + 종료된 회차(다가오는 일정이지만 CLOSED)
    ((select id from course where title = 'Kotlin 입문'),
        '2099-05-11 13:00:00+09:00', '2099-05-11 17:00:00+09:00', '온라인', 1, 'OPEN'),
    ((select id from course where title = 'Kotlin 입문'),
        '2099-06-01 13:00:00+09:00', '2099-06-01 17:00:00+09:00', '온라인', 10, 'CLOSED'),
    -- PostgreSQL 운영: 한국 시간 오전 9시 이전 시작 (UTC로는 전날)
    ((select id from course where title = 'PostgreSQL 운영'),
        '2099-07-01 08:00:00+09:00', '2099-07-01 12:00:00+09:00', '본사 4층 교육장', 15, 'OPEN'),
    -- 테스트 주도 개발: 종료(CLOSED) 과정의 회차
    ((select id from course where title = '테스트 주도 개발'),
        '2020-06-01 09:00:00+09:00', '2020-06-01 18:00:00+09:00', '본사 5층 교육장', 20, 'CLOSED');
-- Spring Boot 기초: 회차 없음 (빈 목록 확인용)
