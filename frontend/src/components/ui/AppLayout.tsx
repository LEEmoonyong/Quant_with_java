import { type ReactNode } from 'react';
import { NavLink, useLocation, Link } from 'react-router-dom';
import { useTheme } from './ThemeProvider';

interface SubItem {
  to: string;
  label: string;
  icon: ReactNode;
}

interface MenuEntry {
  label: string;
  icon: ReactNode;
  /** 단일 링크 (드롭다운 없음) */
  to?: string;
  /** 하위 메뉴 (커서 호버 시 노출) */
  items?: SubItem[];
}

const MENU: MenuEntry[] = [
  { label: '홈', to: '/', icon: <IconHome /> },
  {
    label: '백테스트', icon: <IconChart />, items: [
      { to: '/strategies', label: '전략 목록', icon: <IconList /> },
      { to: '/builder', label: '전략 생성', icon: <IconBuilder /> },
      { to: '/backtest', label: '단일 백테스트', icon: <IconChart /> },
      { to: '/compare', label: '전략 비교', icon: <IconCompare /> },
    ],
  },
  {
    label: '시그널', icon: <IconSignal />, items: [
      { to: '/signals', label: '시그널 목록', icon: <IconList /> },
      { to: '/signal-builder', label: '시그널 생성', icon: <IconBuilder /> },
      { to: '/signal-scanner', label: '시그널 스캐너', icon: <IconSignal /> },
    ],
  },
  {
    label: '포트폴리오', icon: <IconPortfolio />, items: [
      { to: '/portfolio', label: '내 포트폴리오', icon: <IconPortfolio /> },
      { to: '/model', label: '포트폴리오 모델 생성', icon: <IconModel /> },
      { to: '/model-compare', label: '포트폴리오 모델 비교', icon: <IconCompare /> },
    ],
  },
  { label: '실매매', to: '/trading', icon: <IconTrade /> },
  // 집행 = 파이썬 집행기 연동. '실매매' 와 나란히 두되 별개다 — 주문을 내는 것은
  // 이제 집행기 하나뿐이고, 여기는 전략을 넘기고 상태를 보는 곳이다.
  { label: '집행', to: '/execution', icon: <IconTrade /> },
  // AI 데스크. 리서치·리스크·PM 이 검토하고 여기서 CIO(사용자)가 결정한다.
  { label: 'AI 데스크', to: '/desk', icon: <IconModel /> },
];

interface Props {
  children: ReactNode;
}

export function AppLayout({ children }: Props) {
  const location = useLocation();
  const { theme, toggle } = useTheme();

  const isActive = (to: string) =>
    to === '/' ? location.pathname === '/' : location.pathname.startsWith(to);
  const entryActive = (e: MenuEntry) =>
    e.to ? isActive(e.to) : (e.items ?? []).some((i) => isActive(i.to));

  return (
    <div className="min-h-screen flex flex-col bg-bg text-text">
      {/* 상단 가로 네비게이션 */}
      <header className="sticky top-0 z-40 border-b border-border bg-surface/95 backdrop-blur-md">
        <div className="max-w-[1280px] mx-auto flex items-center gap-2 px-6 h-16">
          <Link to="/" className="flex items-baseline gap-1.5 no-underline mr-2 shrink-0" title="홈으로">
            <span className="font-extrabold text-[2.1rem] leading-none tracking-tight">
              <span style={{ color: '#21b573' }}>Q</span>
              <span className="text-text">uant</span>
            </span>
            <span className="text-[1.15rem] font-medium text-text-muted hidden md:inline">with java</span>
          </Link>

          <nav className="flex items-center justify-center gap-1.5 flex-1 flex-wrap">
            {MENU.map((e) =>
              e.items ? (
                <div key={e.label} className="relative group shrink-0">
                  <button
                    type="button"
                    className={`flex items-center gap-2 px-3.5 py-2.5 rounded-md text-[1.05rem] transition-colors bg-transparent border-0 ${
                      entryActive(e)
                        ? 'bg-accent/15 text-accent font-semibold'
                        : 'text-text hover:bg-surface-hover'
                    }`}
                  >
                    <span className="w-[22px] h-[22px] flex items-center justify-center shrink-0">{e.icon}</span>
                    <span>{e.label}</span>
                    <span className="text-text-muted text-[0.7rem]">▾</span>
                  </button>
                  {/* 호버 드롭다운 (pt-1 브리지로 커서 이동 시 닫히지 않게) */}
                  <div className="absolute left-0 top-full pt-1 hidden group-hover:block z-50 min-w-[210px]">
                    <div className="rounded-lg border border-border bg-surface shadow-lift py-1">
                      {e.items.map((i) => (
                        <NavLink
                          key={i.to}
                          to={i.to}
                          className={({ isActive: a }) =>
                            `flex items-center gap-2.5 px-4 py-2.5 text-[1rem] no-underline transition-colors ${
                              a ? 'bg-accent/15 text-accent font-semibold' : 'text-text hover:bg-surface-hover'
                            }`
                          }
                        >
                          <span className="w-5 h-5 flex items-center justify-center shrink-0">{i.icon}</span>
                          <span className="whitespace-nowrap">{i.label}</span>
                        </NavLink>
                      ))}
                    </div>
                  </div>
                </div>
              ) : (
                <NavLink
                  key={e.label}
                  to={e.to!}
                  end={e.to === '/'}
                  className={({ isActive: a }) =>
                    `flex items-center gap-2 px-3.5 py-2.5 rounded-md text-[1.05rem] no-underline transition-colors shrink-0 ${
                      a ? 'bg-accent/15 text-accent font-semibold' : 'text-text hover:bg-surface-hover'
                    }`
                  }
                >
                  <span className="w-[22px] h-[22px] flex items-center justify-center shrink-0">{e.icon}</span>
                  <span>{e.label}</span>
                </NavLink>
              )
            )}
          </nav>

          <div className="flex items-center gap-2 shrink-0">
            <button
              onClick={() => {
                const evt = new KeyboardEvent('keydown', { key: 'k', ctrlKey: true });
                window.dispatchEvent(evt);
              }}
              className="hidden sm:flex items-center gap-1.5 px-2.5 py-2 rounded-md border border-border bg-surface hover:bg-surface-hover text-text-muted hover:text-text text-sm"
              title="명령 팔레트 열기 (Ctrl+K)"
            >
              <span>명령</span>
              <kbd className="px-1.5 py-0.5 bg-surface-hover border border-border rounded text-xs">Ctrl K</kbd>
            </button>
            <button
              onClick={toggle}
              className="flex items-center gap-2 px-3 py-2 rounded-md border border-border bg-surface hover:bg-surface-hover text-text text-sm"
              title="테마 전환"
            >
              <span className="w-5 h-5 flex items-center justify-center shrink-0">
                {theme === 'dark' ? <IconSun /> : <IconMoon />}
              </span>
              <span className="hidden sm:inline">{theme === 'dark' ? '라이트 모드' : '다크 모드'}</span>
            </button>
          </div>
        </div>
      </header>

      <main key={location.pathname} className="flex-1 px-6 py-6 page-enter">
        <div className="max-w-[1280px] mx-auto">{children}</div>
      </main>
    </div>
  );
}

// ─────────────────────────────────────────────────────────────────
// Icons (inline SVG, currentColor)
// ─────────────────────────────────────────────────────────────────
function IconHome() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <path d="M3 10.5L12 3l9 7.5" />
      <path d="M5 10v10a1 1 0 001 1h4v-6h4v6h4a1 1 0 001-1V10" />
    </svg>
  );
}

function IconList() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <line x1="8" y1="6" x2="21" y2="6" />
      <line x1="8" y1="12" x2="21" y2="12" />
      <line x1="8" y1="18" x2="21" y2="18" />
      <circle cx="4" cy="6" r="1" />
      <circle cx="4" cy="12" r="1" />
      <circle cx="4" cy="18" r="1" />
    </svg>
  );
}
function IconBuilder() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <path d="M12 2v4M12 18v4M2 12h4M18 12h4" />
      <circle cx="12" cy="12" r="4" />
    </svg>
  );
}
function IconChart() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <polyline points="3 17 9 11 13 15 21 7" />
      <polyline points="14 7 21 7 21 14" />
    </svg>
  );
}
function IconCompare() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <rect x="3" y="4" width="7" height="16" rx="1" />
      <rect x="14" y="4" width="7" height="16" rx="1" />
    </svg>
  );
}
function IconSignal() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <path d="M3 12h4l3 8 4-16 3 8h4" />
    </svg>
  );
}
function IconModel() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <circle cx="12" cy="12" r="3" />
      <circle cx="5" cy="6" r="2" />
      <circle cx="5" cy="18" r="2" />
      <circle cx="19" cy="6" r="2" />
      <circle cx="19" cy="18" r="2" />
      <path d="M7 6l3 5M7 18l3-5M17 6l-3 5M17 18l-3-5" />
    </svg>
  );
}
function IconPortfolio() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <path d="M3 9.5L12 4l9 5.5" />
      <path d="M5 10v9a1 1 0 001 1h12a1 1 0 001-1v-9" />
      <rect x="10" y="13" width="4" height="7" />
    </svg>
  );
}
function IconTrade() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <path d="M3 7h13l-3-3" />
      <path d="M21 17H8l3 3" />
    </svg>
  );
}
function IconSun() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <circle cx="12" cy="12" r="4" />
      <path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M4.93 19.07l1.41-1.41M17.66 6.34l1.41-1.41" />
    </svg>
  );
}
function IconMoon() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
      <path d="M21 12.79A9 9 0 1111.21 3 7 7 0 0021 12.79z" />
    </svg>
  );
}
