-- FR-03: 관리자 동시 수정 방지(낙관적 락, Course.@Version). 기존 행(시드·dev 데이터)은 DEFAULT 0으로 채워진다.
-- course_session.version은 V2에서 이미 만들었다.
alter table course add column version bigint not null default 0;
