-- 로컬 데모·화면 캡처용 추가 예시 과정 (local 프로필 전용, 테스트용 데이터).
-- test 프로필과 dev·운영 DB에는 적용되지 않는다: application-local.yml의 flyway.locations에만 db/seed-local이 들어 있다.
-- 자동 테스트는 db/seed의 17건을 기준으로 개수를 검사하므로, 데모용 과정은 여기에만 추가한다.
-- 기존 데이터는 지우지 않고, 같은 과정명이 이미 있으면 건너뛴다 (ID·version은 넣지 않는다).
insert into course (title, category, status)
select v.title, v.category, v.status
from (values
    ('쿠버네티스 실무 운영',          'DEVELOPMENT', 'OPEN'),
    ('React 컴포넌트 설계 실습',      'DEVELOPMENT', 'OPEN'),
    ('AWS 클라우드 아키텍처 기초',    'DEVELOPMENT', 'OPEN'),
    ('시큐어 코딩 가이드',            'DEVELOPMENT', 'OPEN'),
    ('코드 리뷰 잘하는 법',           'DEVELOPMENT', 'OPEN'),
    ('Git 브랜치 전략 워크숍',        'DEVELOPMENT', 'CLOSED'),
    ('1:1 미팅 실전 가이드',          'LEADERSHIP',  'OPEN'),
    ('신규 입사자 온보딩 리더 과정',  'LEADERSHIP',  'OPEN'),
    ('비즈니스 글쓰기와 보고',        'LEADERSHIP',  'OPEN'),
    ('SQL 데이터 추출 실습',          'DATA',        'OPEN'),
    ('엑셀 데이터 시각화',            'DATA',        'CLOSED'),
    ('머신러닝 입문',                 'DATA',        'OPEN')
) as v (title, category, status)
where not exists (select 1 from course c where c.title = v.title);
