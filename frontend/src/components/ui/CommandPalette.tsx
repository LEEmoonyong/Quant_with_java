import { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useTheme } from './ThemeProvider';

interface Command {
  id: string;
  label: string;
  group: string;
  shortcut?: string;
  action: () => void;
}

/**
 * Cmd/Ctrl + K 로 호출되는 글로벌 명령 팔레트.
 * 검색해서 즉시 페이지 이동/테마 전환 가능.
 */
export function CommandPalette() {
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState('');
  const [active, setActive] = useState(0);
  const navigate = useNavigate();
  const { toggle: toggleTheme, theme } = useTheme();

  const commands: Command[] = useMemo(
    () => [
      { id: 'nav-home', label: '홈으로 이동', group: '이동', action: () => navigate('/') },
      { id: 'nav-strategies', label: '전략 목록으로 이동', group: '이동', action: () => navigate('/strategies') },
      { id: 'nav-builder', label: '전략 생성으로 이동', group: '이동', action: () => navigate('/builder') },
      { id: 'nav-backtest', label: '단일 백테스트로 이동', group: '이동', action: () => navigate('/backtest') },
      { id: 'nav-compare', label: '전략 비교로 이동', group: '이동', action: () => navigate('/compare') },
      { id: 'nav-signals', label: '시그널 목록으로 이동', group: '이동', action: () => navigate('/signals') },
      { id: 'nav-signal-builder', label: '시그널 생성으로 이동', group: '이동', action: () => navigate('/signal-builder') },
      { id: 'nav-signal-scanner', label: '시그널 스캐너로 이동', group: '이동', action: () => navigate('/signal-scanner') },
      { id: 'nav-model', label: '모델 생성으로 이동', group: '이동', action: () => navigate('/model') },
      { id: 'nav-model-compare', label: '모델 비교로 이동', group: '이동', action: () => navigate('/model-compare') },
      { id: 'nav-portfolio', label: '포트폴리오로 이동', group: '이동', action: () => navigate('/portfolio') },
      { id: 'theme', label: `${theme === 'dark' ? '라이트' : '다크'} 모드로 전환`, group: '설정', action: toggleTheme },
    ],
    [navigate, theme, toggleTheme]
  );

  const filtered = useMemo(() => {
    if (!query.trim()) return commands;
    const q = query.toLowerCase();
    return commands.filter((c) => c.label.toLowerCase().includes(q));
  }, [commands, query]);

  useEffect(() => {
    const handler = (e: KeyboardEvent) => {
      const isMod = e.metaKey || e.ctrlKey;
      if (isMod && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setOpen((v) => !v);
      } else if (e.key === 'Escape' && open) {
        setOpen(false);
      }
    };
    window.addEventListener('keydown', handler);
    return () => window.removeEventListener('keydown', handler);
  }, [open]);

  useEffect(() => {
    if (!open) {
      setQuery('');
      setActive(0);
    }
  }, [open]);

  useEffect(() => {
    setActive(0);
  }, [query]);

  if (!open) return null;

  const run = (cmd: Command) => {
    cmd.action();
    setOpen(false);
  };

  return (
    <div
      className="fixed inset-0 z-[9997] flex items-start justify-center pt-[15vh] bg-black/50 backdrop-blur-sm animate-fade-in"
      onClick={() => setOpen(false)}
    >
      <div
        className="bg-surface border border-border rounded-xl shadow-lift w-[90%] max-w-[560px] overflow-hidden animate-slide-up"
        onClick={(e) => e.stopPropagation()}
      >
        <input
          autoFocus
          type="text"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'ArrowDown') {
              e.preventDefault();
              setActive((a) => Math.min(filtered.length - 1, a + 1));
            } else if (e.key === 'ArrowUp') {
              e.preventDefault();
              setActive((a) => Math.max(0, a - 1));
            } else if (e.key === 'Enter') {
              e.preventDefault();
              const cmd = filtered[active];
              if (cmd) run(cmd);
            }
          }}
          placeholder="명령 검색… (페이지 이동, 테마 등)"
          className="w-full bg-transparent border-0 border-b border-border px-4 py-3 text-base outline-none focus:ring-0 focus:border-border rounded-none"
          style={{ boxShadow: 'none' }}
        />
        <div className="max-h-[50vh] overflow-y-auto py-2">
          {filtered.length === 0 ? (
            <div className="px-4 py-6 text-center text-sm text-text-muted">
              일치하는 명령이 없습니다.
            </div>
          ) : (
            filtered.map((cmd, idx) => (
              <button
                key={cmd.id}
                onClick={() => run(cmd)}
                onMouseEnter={() => setActive(idx)}
                className={`w-full text-left px-4 py-2 flex items-center justify-between bg-transparent border-0 rounded-none ${
                  idx === active ? 'bg-accent/15 text-accent' : 'text-text hover:bg-surface-hover'
                }`}
              >
                <span className="text-sm">{cmd.label}</span>
                <span className="text-xs text-text-muted">{cmd.group}</span>
              </button>
            ))
          )}
        </div>
        <div className="px-4 py-2 border-t border-border text-xs text-text-muted flex items-center justify-between">
          <span>↑↓ 이동 · Enter 선택 · Esc 닫기</span>
          <span>Ctrl/⌘+K</span>
        </div>
      </div>
    </div>
  );
}
