import { Link } from 'react-router-dom';

export function NavBar() {
  return (
    <nav style={{ padding: '1rem 2rem', background: '#1e293b', display: 'flex', gap: '1.5rem' }}>
      <Link to="/" style={{ color: '#fff', textDecoration: 'none', fontWeight: 600 }}>전략 설정</Link>
      <Link to="/compare" style={{ color: '#94a3b8', textDecoration: 'none' }}>전략 비교</Link>
      <Link to="/result" style={{ color: '#94a3b8', textDecoration: 'none' }}>결과 대시보드</Link>
    </nav>
  );
}
