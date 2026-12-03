import { Link, useLocation } from 'react-router-dom';

/**
 * 모든 화면 위의 공통 메뉴 바.
 * "내 신청 내역"(FR-07)은 아직 화면이 없어 넣지 않았다.
 * 로그인 사용자 이름·로그아웃은 사용자 정보 API가 없고, 임시 HTTP Basic 인증은 로그아웃을 지원하지 않아 넣지 않았다.
 */
export default function AppHeader() {
  const { pathname } = useLocation();
  const inAdmin = pathname.startsWith('/admin');
  return (
    <header className="app-header">
      <div className="app-header-inner">
        <Link to="/" className="app-brand">
          EduHub
        </Link>
        <nav className="app-nav">
          <Link to="/" className={inAdmin ? undefined : 'active'}>
            교육과정
          </Link>
          <Link to="/admin/courses" className={inAdmin ? 'active' : undefined}>
            과정 관리
          </Link>
        </nav>
      </div>
    </header>
  );
}
