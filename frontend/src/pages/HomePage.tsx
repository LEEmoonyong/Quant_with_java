import { useEffect, useState, type ReactNode } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api';
import { useModelStore } from '../hooks/useModelStore';
import { usePortfolioStore } from '../hooks/usePortfolioStore';
import { useComparisonStore } from '../hooks/useComparisonStore';
import { AnimatedNumber } from '../components/ui/AnimatedNumber';

export function HomePage() {
  const navigate = useNavigate();
  const { models } = useModelStore();
  const { portfolios, activePortfolio } = usePortfolioStore();
  const { comparisons } = useComparisonStore();

  type ActivityKind = 'strategy' | 'signal' | 'model' | 'comparison' | 'portfolio';
  interface ActivityItem {
    id: string;
    kind: ActivityKind;
    title: string;
    description: string;
    timestamp: number;
    to: string;
  }

  const [strategyCount, setStrategyCount] = useState(0);
  const [recentStrategies, setRecentStrategies] = useState<{ id: string; name: string; updatedAt: number }[]>([]);
  const [signalCount, setSignalCount] = useState(0);
  const [recentSignals, setRecentSignals] = useState<{ id: string; name: string; updatedAt: number }[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const list = await api.getUserStrategies();
        if (cancelled) return;
        setStrategyCount(list.length);
        const defs = await Promise.all(
          list.slice(0, 12).map((s) =>
            api.getUserStrategy(s.id).then((d) => ({ id: s.id, name: s.name, updatedAt: d.updatedAt })).catch(() => null)
          )
        );
        const valid = defs.filter((x): x is { id: string; name: string; updatedAt: number } => !!x);
        valid.sort((a, b) => (b.updatedAt ?? 0) - (a.updatedAt ?? 0));
        if (!cancelled) setRecentStrategies(valid);
      } catch { /* ignore */ }
      finally { if (!cancelled) setLoading(false); }
    })();
    return () => { cancelled = true; };
  }, []);

  useEffect(() => {
    let cancelled = false;
    api.getSignals().then((list) => {
      if (cancelled) return;
      setSignalCount(list.length);
      const mapped = list
        .map((s) => ({ id: s.id, name: s.name, updatedAt: s.updatedAt ? new Date(s.updatedAt).getTime() : 0 }))
        .sort((a, b) => b.updatedAt - a.updatedAt);
      setRecentSignals(mapped);
    }).catch(() => { /* ignore */ });
    return () => { cancelled = true; };
  }, []);

  // 모든 활동을 합쳐서 시간순 정렬
  const activities: ActivityItem[] = [
    ...recentStrategies.map<ActivityItem>((s) => ({
      id: `strategy-${s.id}`,
      kind: 'strategy',
      title: s.name,
      description: '전략 수정',
      timestamp: s.updatedAt,
      to: '/strategies',
    })),
    ...recentSignals.map<ActivityItem>((s) => ({
      id: `signal-${s.id}`,
      kind: 'signal',
      title: s.name,
      description: '시그널 수정',
      timestamp: s.updatedAt,
      to: '/signals',
    })),
    ...models.map<ActivityItem>((m) => ({
      id: `model-${m.id}`,
      kind: 'model',
      title: m.name,
      description: '모델 수정',
      timestamp: new Date(m.updatedAt).getTime(),
      to: '/model',
    })),
    ...comparisons.map<ActivityItem>((c) => ({
      id: `comparison-${c.id}`,
      kind: 'comparison',
      title: c.title,
      description: `전략 비교 (${c.strategyNames.length}개)`,
      timestamp: new Date(c.createdAt).getTime(),
      to: '/compare',
    })),
    ...portfolios.map<ActivityItem>((p) => ({
      id: `portfolio-${p.id}`,
      kind: 'portfolio',
      title: p.name,
      description: '포트폴리오 수정',
      timestamp: new Date(p.updatedAt).getTime(),
      to: '/portfolio',
    })),
  ]
    .filter((a) => Number.isFinite(a.timestamp) && a.timestamp > 0)
    .sort((a, b) => b.timestamp - a.timestamp)
    .slice(0, 5);

  const hour = new Date().getHours();
  const greeting =
    hour < 5 ? '늦은 시간이네요' :
    hour < 12 ? '좋은 아침입니다' :
    hour < 18 ? '오늘도 화이팅' :
    '좋은 저녁입니다';
  const todayKR = new Date().toLocaleDateString('ko-KR', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'long' });

  return (
    <div className="flex flex-col gap-6">
      {/* Hero / Welcome */}
      <section className="relative overflow-hidden rounded-2xl border border-border bg-gradient-to-br from-accent/20 via-surface to-surface p-6 md:p-8">
        <div className="absolute -right-10 -top-10 w-48 h-48 rounded-full bg-accent/15 blur-3xl pointer-events-none" />
        <div className="absolute -right-20 -bottom-20 w-72 h-72 rounded-full bg-accent/10 blur-3xl pointer-events-none" />
        <div className="relative">
          <h1 className="text-2xl md:text-3xl font-semibold mb-1">{greeting} 👋</h1>
          <div className="text-xs text-text-muted mb-2">{todayKR}</div>
          <p className="text-text-muted max-w-2xl">
            Quant with java에 오신 것을 환영합니다. 전략과 모델을 만들고, 백테스트를 돌리고,
            비교하여 당신의 포트폴리오를 구성해보세요.
          </p>
          <div className="flex flex-wrap gap-2 mt-5">
            <button
              onClick={() => navigate('/builder')}
              className="px-4 py-2 bg-accent text-white rounded-md hover:opacity-90 text-sm font-medium"
            >
              + 새 전략 만들기
            </button>
            <button
              onClick={() => navigate('/model')}
              className="px-4 py-2 bg-accent text-white rounded-md hover:opacity-90 text-sm font-medium"
            >
              + 새 모델 만들기
            </button>
            <button
              onClick={() => navigate('/signal-scanner')}
              className="px-4 py-2 border border-border bg-surface text-text rounded-md hover:bg-surface-hover text-sm font-medium"
            >
              🔍 시그널 스캐너
            </button>
          </div>
        </div>
      </section>

      {/* Stats */}
      <section className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-5 gap-3">
        <StatCard
          label="등록된 전략"
          value={strategyCount}
          loading={loading}
          accent="accent"
          icon={<StatIcon variant="strategy" />}
          onClick={() => navigate('/strategies')}
        />
        <StatCard
          label="생성된 시그널"
          value={signalCount}
          accent="purple"
          icon={<StatIcon variant="signal" />}
          onClick={() => navigate('/signals')}
        />
        <StatCard
          label="생성된 모델"
          value={models.length}
          accent="success"
          icon={<StatIcon variant="model" />}
          onClick={() => navigate('/model')}
        />
        <StatCard
          label="포트폴리오"
          value={portfolios.length}
          accent="warning"
          icon={<StatIcon variant="portfolio" />}
          onClick={() => navigate('/portfolio')}
        />
        <StatCard
          label="저장된 비교"
          value={comparisons.length}
          accent="error"
          icon={<StatIcon variant="compare" />}
          onClick={() => navigate('/compare')}
        />
      </section>

      {/* Main grid: Quick actions + Recent + Tips */}
      <section className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        {/* Quick actions */}
        <div className="lg:col-span-2 rounded-xl border border-border bg-surface p-5">
          <div className="flex items-center justify-between mb-3">
            <h2 className="text-base font-semibold m-0">바로가기</h2>
            <span className="text-xs text-text-muted">자주 사용하는 기능</span>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <QuickCard
              title="전략 생성"
              description="진입·청산·필터 규칙으로 나만의 전략 구성"
              accent="from-blue-500/20"
              onClick={() => navigate('/builder')}
            />
            <QuickCard
              title="단일 백테스트"
              description="전략 하나를 선택해 빠르게 결과 확인"
              accent="from-emerald-500/20"
              onClick={() => navigate('/backtest')}
            />
            <QuickCard
              title="전략 비교"
              description="여러 전략을 같은 기간으로 오버레이 비교"
              accent="from-amber-500/20"
              onClick={() => navigate('/compare')}
            />
            <QuickCard
              title="모델 백테스트"
              description="주식·채권·대체·현금 자산배분 모델 시뮬레이션"
              accent="from-purple-500/20"
              onClick={() => navigate('/model')}
            />
            <QuickCard
              title="시그널 생성"
              description="기업가치·매수 규칙으로 종목 탐색용 시그널 정의"
              accent="from-fuchsia-500/20"
              onClick={() => navigate('/signal-builder')}
            />
            <QuickCard
              title="시그널 스캐너"
              description="최근 거래일 기준 매수 신호 종목을 시총순으로 탐색"
              accent="from-cyan-500/20"
              onClick={() => navigate('/signal-scanner')}
            />
          </div>
        </div>

        {/* Recent activity */}
        <div className="rounded-xl border border-border bg-surface p-5">
          <div className="flex items-center justify-between mb-3">
            <h2 className="text-base font-semibold m-0">최근 활동</h2>
            <span className="text-xs text-text-muted">전략 · 시그널 · 모델 · 비교 · 포트폴리오</span>
          </div>
          {loading ? (
            <div className="flex flex-col gap-2">
              <div className="skeleton h-12 rounded-md" />
              <div className="skeleton h-12 rounded-md" />
              <div className="skeleton h-12 rounded-md" />
            </div>
          ) : activities.length === 0 ? (
            <div className="text-sm text-text-muted py-4 text-center">
              아직 활동이 없습니다.
              <button
                onClick={() => navigate('/builder')}
                className="block mx-auto mt-2 text-accent hover:underline bg-transparent p-0 border-0 text-sm"
              >
                + 첫 전략 만들기
              </button>
            </div>
          ) : (
            <ul className="flex flex-col gap-2">
              {activities.map((a) => (
                <li key={a.id}>
                  <button
                    onClick={() => navigate(a.to)}
                    className="w-full text-left rounded-md border border-border bg-bg/40 hover:bg-surface-hover px-3 py-2 transition-colors flex items-start gap-3"
                  >
                    <ActivityBadge kind={a.kind} />
                    <div className="flex-1 min-w-0">
                      <div className="text-sm font-medium truncate">{a.title}</div>
                      <div className="text-xs text-text-muted mt-0.5 flex items-center gap-1.5">
                        <span>{a.description}</span>
                        <span>·</span>
                        <span>{formatRelative(a.timestamp)}</span>
                      </div>
                    </div>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      </section>

      {/* Portfolio summary */}
      {activePortfolio && (
        <section className="rounded-xl border border-border bg-surface p-5">
          <div className="flex items-center justify-between mb-3">
            <h2 className="text-base font-semibold m-0">활성 포트폴리오</h2>
            <button
              onClick={() => navigate('/portfolio')}
              className="text-xs text-accent hover:underline bg-transparent p-0 border-0"
            >
              상세 보기 →
            </button>
          </div>
          <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
            <MiniStat label="이름" value={activePortfolio.name} />
            <MiniStat label="기준 통화" value={activePortfolio.baseCurrency} />
            <MiniStat
              label="보유 자산"
              value={`${activePortfolio.lots.length}건`}
            />
            <MiniStat
              label="현금 통화"
              value={`${activePortfolio.cashLots.length}개`}
            />
          </div>
        </section>
      )}

      {/* 시작 가이드 — 페이지별 상세 사용법 (아코디언) */}
      <GuideSection navigate={navigate} />

      {/* Footer */}
      <div className="text-center text-xs text-text-muted py-4">
        Quant with java · 백테스트, 비교, 자산배분 시뮬레이션, 포트폴리오 추적
      </div>
    </div>
  );
}

// ─────────────────────────────────────────────────────────────────
// Subcomponents
// ─────────────────────────────────────────────────────────────────
type AccentColor = 'accent' | 'success' | 'warning' | 'error' | 'purple';

function StatCard({
  label, value, loading, accent, icon, onClick,
}: {
  label: string;
  value: number;
  loading?: boolean;
  accent: AccentColor;
  icon?: ReactNode;
  onClick?: () => void;
}) {
  const accentClass: Record<AccentColor, string> = {
    accent: 'bg-accent/15 text-accent',
    success: 'bg-success/15 text-success',
    warning: 'bg-warning/15 text-warning',
    error: 'bg-error/15 text-error',
    purple: 'bg-purple-500/15 text-purple-500',
  };
  return (
    <button
      onClick={onClick}
      className="text-left rounded-xl border border-border bg-surface p-4 hover:border-accent/50 hover:-translate-y-0.5 transition-all"
    >
      <div className="flex items-start justify-between mb-2">
        <span className="text-xs text-text-muted">{label}</span>
        <span className={`w-7 h-7 rounded-md flex items-center justify-center ${accentClass[accent]}`}>
          {icon}
        </span>
      </div>
      <div className="text-2xl font-semibold font-mono">
        {loading ? <span className="skeleton inline-block w-12 h-7 align-middle" /> : <AnimatedNumber value={value} />}
      </div>
    </button>
  );
}

function QuickCard({
  title, description, accent, onClick,
}: {
  title: string;
  description: string;
  accent: string;
  onClick: () => void;
}) {
  return (
    <button
      onClick={onClick}
      className={`relative overflow-hidden text-left rounded-lg border border-border bg-gradient-to-br ${accent} to-surface p-4 hover:border-accent/50 hover:-translate-y-0.5 transition-all`}
    >
      <div className="text-sm font-semibold mb-1">{title}</div>
      <div className="text-xs text-text-muted leading-relaxed">{description}</div>
      <div className="absolute right-3 bottom-3 text-text-muted">→</div>
    </button>
  );
}

function MiniStat({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-md border border-border bg-bg/40 px-3 py-2">
      <div className="text-xs text-text-muted">{label}</div>
      <div className="text-sm font-medium truncate mt-0.5">{value}</div>
    </div>
  );
}

// ─────────────────────────────────────────────────────────────────
// 시작 가이드 (페이지별 상세 사용법)
// ─────────────────────────────────────────────────────────────────
interface GuideStep {
  title: string;
  description: string;
}

interface GuideChapter {
  id: string;
  to: string;
  emoji: string;
  title: string;
  intro: string;
  steps: GuideStep[];
  tips?: string[];
}

const GUIDES: GuideChapter[] = [
  {
    id: 'strategies',
    to: '/strategies',
    emoji: '📋',
    title: '전략 목록 사용법',
    intro: '내가 만든 전략을 한눈에 확인하고 관리하는 화면입니다.',
    steps: [
      {
        title: '저장된 전략 한눈에 보기',
        description:
          '왼쪽 사이드바의 "전략 목록" 메뉴를 클릭하면, Strategy Builder에서 만든 모든 전략이 카드 형태로 나열됩니다. 각 카드에는 전략 이름, 짧은 설명, 그리고 진입/청산/필터 규칙의 개수와 손절·익절 설정이 한 줄 요약으로 표시됩니다.',
      },
      {
        title: '자세히 보기로 전체 설정 확인',
        description:
          '"자세히 보기" 버튼을 누르면 그 전략의 모든 설정(진입 조건, 청산 조건, 필터, 기업가치 조건, 리스크 관리, 유니버스)이 단계별로 펼쳐집니다. 그룹 간 OR / 그룹 내 AND 결합 규칙도 확인할 수 있습니다.',
      },
      {
        title: '전략 삭제',
        description:
          '카드 우측의 "삭제" 버튼을 누르면 확인 모달이 뜨고, 확인 후 해당 전략이 영구 삭제됩니다. 삭제된 전략은 복구할 수 없으니 주의하세요.',
      },
    ],
    tips: [
      '전략이 없으면 "+ 첫 전략 만들기" 버튼이 자동으로 노출됩니다.',
      '전략 이름을 짧고 의미 있게 지으면 비교 화면에서 가독성이 좋아집니다.',
    ],
  },
  {
    id: 'builder',
    to: '/builder',
    emoji: '🛠',
    title: '전략 생성 (Strategy Builder) 사용법',
    intro:
      '지표 기반의 진입/청산 규칙과 종목 유니버스, 리스크 관리를 조합해 나만의 전략을 만드는 화면입니다.',
    steps: [
      {
        title: '1단계 — 기본 정보 입력',
        description:
          '전략 이름과 설명을 입력합니다. 나중에 어떤 전략인지 알아볼 수 있도록 의도(예: "RSI 30 진입, 7%익절 / 3%손절")를 짧게 적어 두는 것을 권장합니다.',
      },
      {
        title: '2단계 — 유니버스 설정',
        description:
          '백테스트 대상 종목 범위를 정합니다. 직접 종목 티커를 멀티 선택하거나, 섹터·산업·시가총액 그룹으로 자동 구성할 수 있습니다. 섹터/산업 모드는 Virtual ETF로 합성되어 단일 지수처럼 동작합니다.',
      },
      {
        title: '3단계 — 진입/청산 규칙',
        description:
          '지표(SMA, RSI, MACD 등)와 비교 연산자(>, <, cross 등)를 조합해 규칙을 만듭니다. 여러 규칙은 그룹으로 묶을 수 있고, 그룹 내부는 AND, 그룹 사이는 OR로 결합됩니다.',
      },
      {
        title: '4단계 — 기업가치 조건 (선택)',
        description:
          'PER, PBR, ROE 등 기업가치 메트릭으로 종목을 필터링합니다. "값 비교(>, <, between)" 또는 "랭킹(topN, bottomN)" 형태로 조건을 추가할 수 있습니다.',
      },
      {
        title: '5단계 — 리스크 관리',
        description:
          '손절(Stop Loss), 익절(Take Profit), 트레일링 스탑 퍼센트를 지정합니다. 진입 가격 대비 % 단위로 동작하며, 0%로 설정하면 비활성화됩니다.',
      },
      {
        title: '저장',
        description:
          '"저장" 버튼을 누르면 전략이 저장되고, 단일 백테스트 / 전략 비교 화면에서 즉시 선택할 수 있게 됩니다.',
      },
    ],
    tips: [
      '규칙을 너무 복잡하게 짜면 신호가 거의 발생하지 않을 수 있습니다. 처음에는 규칙 2~3개로 시작해 보세요.',
      '저장 후에도 언제든 다시 들어와 수정할 수 있습니다.',
    ],
  },
  {
    id: 'backtest',
    to: '/backtest',
    emoji: '📈',
    title: '단일 백테스트 사용법',
    intro: '저장된 전략 하나를 골라 정해진 기간에 백테스트를 실행하고 성과를 분석합니다.',
    steps: [
      {
        title: '백테스트 기간 설정',
        description:
          '봉 타입(일봉/주봉/시간봉 등)과 시작일·종료일을 지정합니다. 우측의 빠른 버튼(1개월, 3개월, 1년 등)으로 자주 쓰는 구간을 한 번에 적용할 수 있습니다.',
      },
      {
        title: '전략 선택',
        description:
          '전략 드롭다운에서 Strategy Builder로 만든 전략을 선택합니다. 선택하면 "선택 전략 요약" 카드에 유니버스, 기업가치, 리스크 관리, 규칙 그룹 수가 표시됩니다.',
      },
      {
        title: '초기 자본 / 레버리지 입력',
        description:
          '초기 자본은 시뮬레이션 시작 시점의 현금이며, 레버리지는 1 이상의 배수로 입력합니다. 일반적으로 1로 두고 시작합니다.',
      },
      {
        title: '실행 & 결과 분석',
        description:
          '"실행"을 누르면 잠시 후 메트릭 카드(수익률, 승률, MDD, 샤프, 거래수), 자산 곡선, 드로다운, 캔들+매수·매도 마커, 월별 수익률 히트맵, 거래 내역, 상세 거래 로그가 표시됩니다.',
      },
      {
        title: '리포트 다운로드 / 벤치마크 비교',
        description:
          '결과 영역 우상단의 "리포트 다운로드"로 텍스트 리포트를 받을 수 있고, 하단의 벤치마크 비교 섹션에서 SPY 등과 성과를 비교할 수 있습니다.',
      },
    ],
    tips: [
      '시작일이 종료일보다 늦거나 종료일이 미래이면 실행 버튼이 비활성화됩니다.',
      '"진단" 영역의 거부된 진입 / warmup 스킵 수치는 전략이 의도대로 동작했는지 확인하는 데 유용합니다.',
    ],
  },
  {
    id: 'compare',
    to: '/compare',
    emoji: '⚖️',
    title: '전략 비교 사용법',
    intro: '여러 전략을 같은 기간으로 한꺼번에 돌려 성과를 한 화면에서 비교합니다.',
    steps: [
      {
        title: '비교할 전략 선택',
        description:
          '체크박스로 2개 이상의 전략을 선택합니다. 모든 전략은 각자 저장된 유니버스로 실행되므로 종목을 별도로 지정할 필요가 없습니다.',
      },
      {
        title: '기간 / 봉 타입 설정',
        description:
          '단일 백테스트와 동일하게 봉 타입, 시작일, 종료일을 지정합니다. 빠른 버튼으로 1개월~5년 구간을 한 번에 적용할 수 있습니다.',
      },
      {
        title: '비교 실행',
        description:
          '"비교 실행" 버튼을 누르면 선택한 전략들이 동시에 백테스트됩니다. 결과 영역에는 종합 메트릭 테이블, 자산곡선 오버레이 차트, 위험·수익률 산점도가 차례로 표시됩니다.',
      },
      {
        title: '오버레이 모드 전환',
        description:
          '자산곡선 차트 상단의 토글로 "정규화(시작=100) / 원본 금액 / 드로다운" 세 가지 보기 방식을 전환할 수 있습니다. 정규화 모드가 가장 직관적입니다.',
      },
      {
        title: '비교 결과 저장',
        description:
          '"비교 결과 저장" 버튼으로 제목을 지정해 저장하면, 이후 같은 화면 하단의 "저장된 비교" 목록에서 다시 불러올 수 있습니다.',
      },
    ],
    tips: [
      '전략 이름이 길면 차트 범례가 잘릴 수 있으니 짧게 짓는 것이 좋습니다.',
      '비교는 같은 기간·봉 타입에서만 의미가 있으므로 기간을 통일해 주세요.',
    ],
  },
  {
    id: 'signal-builder',
    to: '/signal-builder',
    emoji: '✨',
    title: '시그널 생성 사용법',
    intro:
      '유니버스·리스크 관리 없이, 기업가치 조건과 매수 규칙만으로 "매수 신호"를 정의하는 화면입니다.',
    steps: [
      {
        title: '1단계 — 기업가치 조건 (선택)',
        description:
          'PER, PBR, ROE 등 기업가치 메트릭으로 종목 후보를 좁힙니다. 생략해도 되며, 매수 규칙만으로도 시그널을 만들 수 있습니다.',
      },
      {
        title: '2단계 — 매수 규칙',
        description:
          '지표(RSI, 이동평균, MACD 등)와 조건을 조합해 매수 신호 조건을 정의합니다. 그룹 내 조건은 AND, 그룹 간은 OR로 결합됩니다. 전략과 달리 청산 규칙은 없습니다.',
      },
      {
        title: '3단계 — 검토 & 저장',
        description:
          '이름과 설명을 입력하고 저장하면 "시그널 목록"에 추가되고, "시그널 스캐너"에서 종목 탐색에 사용할 수 있습니다.',
      },
    ],
    tips: [
      '시그널은 "지금 어떤 종목을 살까?"를 찾는 용도입니다. 매도/리스크 관리는 전략(Strategy)에서 다룹니다.',
      '조건을 너무 빡빡하게 잡으면 스캔 결과가 0건이 될 수 있습니다.',
    ],
  },
  {
    id: 'signal-scanner',
    to: '/signal-scanner',
    emoji: '🔍',
    title: '시그널 스캐너 사용법',
    intro: '생성한 시그널을 여러 종목에 적용해 가장 최근 거래일 종가 기준 매수 신호 종목을 찾습니다.',
    steps: [
      {
        title: '시그널 선택',
        description:
          '스캔에 사용할 시그널을 드롭다운에서 선택합니다. 시그널이 없으면 "시그널 생성"에서 먼저 만들어야 합니다.',
      },
      {
        title: '증시 선택',
        description:
          '"모든 증시"를 선택하거나, NASDAQ / NYSE를 개별 선택합니다. "모든 증시"를 체크하면 개별 증시 선택은 비활성화됩니다. (거래소 분류는 best-effort)',
      },
      {
        title: '섹터 선택',
        description:
          '"모든 섹터" 또는 원하는 섹터를 멀티 선택합니다. "모든 섹터" 체크 시 개별 섹터 선택은 비활성화됩니다.',
      },
      {
        title: '스캔 실행 & 결과 확인',
        description:
          '평가 종목 상한(시총 상위 N개)을 정하고 실행하면, 매수 신호가 발생한 종목이 시가총액 내림차순으로 표시됩니다. 티커·회사명·거래소·섹터·시가총액·최근 종가·전일 대비 변동률·기준일을 확인할 수 있습니다.',
      },
    ],
    tips: [
      '첫 스캔은 종목별 시세 조회로 다소 느릴 수 있으며 이후 캐시되어 빨라집니다.',
      '매수 신호는 시그널의 매수 규칙을 각 종목의 최신 봉에 적용해 판정합니다. 투자 판단의 참고용입니다.',
    ],
  },
  {
    id: 'model',
    to: '/model',
    emoji: '🧩',
    title: '모델 생성 사용법',
    intro:
      '주식 / 채권 / 대체자산 / 현금 4가지 카테고리로 자산배분 모델을 만들고, 리밸런싱을 포함한 장기 시뮬레이션을 실행합니다.',
    steps: [
      {
        title: '모델 이름 / 기준 통화 설정',
        description:
          '모델에 식별 가능한 이름을 짓고, 기준 통화(KRW/USD 등)를 선택합니다. 모든 카테고리 평가액이 이 통화로 환산되어 표시됩니다.',
      },
      {
        title: '카테고리 비중 설정',
        description:
          '주식·채권·대체·현금의 비중(%)을 입력합니다. 합계는 100%가 되어야 합니다. 예: 주식 60 / 채권 30 / 대체 5 / 현금 5.',
      },
      {
        title: '카테고리 내부 holding 구성',
        description:
          '각 카테고리에 속할 종목/전략/예금을 추가합니다. 주식 카테고리에서는 "Strategy Builder 전략"과 "buy & hold 종목"을 섞어서 넣을 수 있고, 채권은 ETF, 대체는 금/원유/부동산 등을 선택합니다.',
      },
      {
        title: '리밸런싱 주기 선택',
        description:
          '월간/분기/연간 등 리밸런싱 주기를 정합니다. 정해진 주기마다 카테고리 비중이 다시 목표치로 맞춰지며, 그 사이 구간의 실제 가격 변동은 시장 수익률로 누적됩니다.',
      },
      {
        title: '백테스트 실행 & 분석',
        description:
          '시작일, 종료일, 초기 자본을 지정하고 실행하면, 전체 자산 곡선과 함께 카테고리별(주식/채권/대체/현금) 일자별 평가액 라인 차트, 카테고리 시장 수익률 요약 카드, 종목별 상세 라인을 확인할 수 있습니다.',
      },
    ],
    tips: [
      '대체 자산 비중이 채워지지 않을 경우 남는 금액은 자동으로 채권/현금으로 흡수됩니다.',
      '모델은 로컬 저장되므로 브라우저를 닫아도 유지됩니다.',
    ],
  },
  {
    id: 'model-compare',
    to: '/model-compare',
    emoji: '🔬',
    title: '모델 비교 사용법',
    intro: '여러 자산배분 모델을 같은 기간으로 돌려 어떤 모델이 더 안정적이고 효율적인지 비교합니다.',
    steps: [
      {
        title: '모델 선택',
        description:
          '드롭다운/체크박스에서 비교하고 싶은 모델 2개 이상을 선택합니다. 모델이 없으면 "모델 생성" 메뉴에서 먼저 만들어야 합니다.',
      },
      {
        title: '공통 백테스트 설정',
        description:
          '시작일, 종료일, 초기 자본, 벤치마크(SPY 등)을 지정합니다. 기본 기간은 최근 1년입니다.',
      },
      {
        title: '실행 & 오버레이 확인',
        description:
          '실행하면 모델별 자산곡선이 한 차트에 겹쳐서 그려지고, 메트릭 테이블에서 가장 우수한 모델과 가장 나쁜 모델이 자동으로 강조됩니다.',
      },
      {
        title: '벤치마크 대비 알파/베타',
        description:
          '하단에 모델 vs 벤치마크의 알파, 베타, 상관계수가 표시되어, 시장 대비 초과 수익과 변동성 민감도를 확인할 수 있습니다.',
      },
    ],
    tips: [
      '모델 이름을 의도 중심(예: "60/40 보수형", "성장형 위험중심")으로 지으면 비교가 쉬워집니다.',
    ],
  },
  {
    id: 'portfolio',
    to: '/portfolio',
    emoji: '💼',
    title: '포트폴리오 사용법',
    intro:
      '실제로 보유 중인 자산(주식·채권·대체·현금)을 기록하고 평가액·통화 환산·자산곡선을 추적합니다.',
    steps: [
      {
        title: '포트폴리오 생성 / 활성화',
        description:
          '처음 진입하면 "내 포트폴리오"가 자동 생성됩니다. 여러 개를 만들어 두고 상단의 드롭다운에서 활성 포트폴리오를 전환할 수 있습니다.',
      },
      {
        title: '자산 추가 (lot 단위)',
        description:
          '주식·채권·대체 카테고리에서 "추가" 버튼으로 종목을 등록합니다. 한 번의 매수가 1 lot이 되며, 매수일·매수가·수량·통화를 입력합니다. 종목 검색 시 현재가가 함께 표시됩니다.',
      },
      {
        title: '통화 자동 잠금',
        description:
          '티커 접미사(.KS, .T, .L 등)에 따라 통화가 자동 선택됩니다. 예: 005930.KS는 KRW, AAPL은 USD, 7203.T는 JPY. 잠금 해제 후 수동 변경도 가능합니다.',
      },
      {
        title: '현금 자산',
        description:
          '현금 카테고리에서 통화별 잔액과 연 이자율(참고용)을 등록합니다. 여러 통화를 동시에 보유할 수 있고, 기준 통화로 자동 환산됩니다.',
      },
      {
        title: '자산곡선 / 파이 차트 보기',
        description:
          '상단에 카테고리별 비중 파이 차트가 표시되고(호버 시 상세), 그 아래에 매수일부터 현재까지의 평가액 추이가 자산곡선으로 그려집니다.',
      },
      {
        title: '수정 / 삭제',
        description:
          '각 lot 행의 "수정" 버튼으로 매수가·수량·날짜 등을 변경할 수 있고, "삭제"로 제거할 수 있습니다. 변경 사항은 자동 저장됩니다.',
      },
    ],
    tips: [
      '시장 데이터가 없는 자산(부동산 등)은 "현재 평가액"을 수동으로 입력해 곡선에 반영할 수 있습니다.',
      '포트폴리오 데이터는 브라우저 로컬에만 저장됩니다. 다른 기기로 옮기려면 백업이 필요합니다.',
    ],
  },
];

function GuideSection({ navigate }: { navigate: (to: string) => void }) {
  const [openId, setOpenId] = useState<string | null>(null);
  return (
    <section className="rounded-xl border border-border bg-surface p-5 md:p-6">
      <div className="flex items-center justify-between mb-4 flex-wrap gap-2">
        <h2 className="text-base md:text-lg font-semibold m-0 flex items-center gap-2">
          <span>💡</span> 시작 가이드
        </h2>
        <span className="text-xs text-text-muted">
          각 항목을 클릭하면 해당 페이지의 단계별 사용법이 펼쳐집니다.
        </span>
      </div>

      <div className="flex flex-col gap-2">
        {GUIDES.map((g) => {
          const open = openId === g.id;
          return (
            <div
              key={g.id}
              className={`rounded-lg border transition-colors ${
                open ? 'border-accent/40 bg-bg/40' : 'border-border bg-bg/20 hover:bg-surface-hover'
              }`}
            >
              <button
                onClick={() => setOpenId(open ? null : g.id)}
                className="w-full text-left flex items-center gap-3 px-4 py-3 bg-transparent border-0"
              >
                <span className="text-xl select-none">{g.emoji}</span>
                <div className="flex-1 min-w-0">
                  <div className="text-sm font-semibold">{g.title}</div>
                  <div className="text-xs text-text-muted mt-0.5 truncate">{g.intro}</div>
                </div>
                <span
                  className={`shrink-0 text-text-muted transition-transform ${open ? 'rotate-90' : ''}`}
                  aria-hidden
                >
                  ›
                </span>
              </button>

              {open && (
                <div className="px-4 pb-4 pt-1 animate-fade-in">
                  <div className="border-l-2 border-accent/40 pl-4 ml-3 flex flex-col gap-3">
                    {g.steps.map((step, idx) => (
                      <div key={idx} className="relative">
                        <div className="absolute -left-[22px] top-0 w-5 h-5 rounded-full bg-accent text-white text-[0.7rem] font-semibold flex items-center justify-center">
                          {idx + 1}
                        </div>
                        <div className="text-sm font-medium text-text">{step.title}</div>
                        <div className="text-sm text-text-muted leading-relaxed mt-1">
                          {step.description}
                        </div>
                      </div>
                    ))}
                  </div>

                  {g.tips && g.tips.length > 0 && (
                    <div className="mt-4 rounded-md bg-surface-hover/60 border border-border px-3 py-2">
                      <div className="text-xs font-semibold text-text mb-1.5">💡 팁</div>
                      <ul className="list-disc pl-5 text-xs text-text-muted leading-relaxed space-y-0.5">
                        {g.tips.map((t, i) => (
                          <li key={i}>{t}</li>
                        ))}
                      </ul>
                    </div>
                  )}

                  <div className="mt-4 flex justify-end">
                    <button
                      onClick={() => navigate(g.to)}
                      className="px-3 py-1.5 bg-accent text-white rounded-md hover:opacity-90 text-sm"
                    >
                      바로 이동 →
                    </button>
                  </div>
                </div>
              )}
            </div>
          );
        })}
      </div>

      <div className="mt-5 pt-4 border-t border-border text-xs text-text-muted flex items-center justify-between flex-wrap gap-2">
        <span>
          단축키 <kbd className="px-1.5 py-0.5 mx-1 bg-surface-hover border border-border rounded text-[0.7rem] font-mono">Ctrl K</kbd>
          로 명령 팔레트를 열어 어느 페이지든 즉시 이동할 수 있습니다.
        </span>
        <span>좌측 사이드바 하단에서 다크 ↔ 라이트 테마 전환 가능</span>
      </div>
    </section>
  );
}

function formatRelative(ts: number): string {
  const now = Date.now();
  const diff = Math.max(0, now - ts);
  const min = Math.floor(diff / 60000);
  if (min < 1) return '방금 전';
  if (min < 60) return `${min}분 전`;
  const hr = Math.floor(min / 60);
  if (hr < 24) return `${hr}시간 전`;
  const day = Math.floor(hr / 24);
  if (day < 7) return `${day}일 전`;
  return new Date(ts).toLocaleDateString('ko-KR', { month: 'short', day: 'numeric' });
}

function ActivityBadge({ kind }: { kind: 'strategy' | 'signal' | 'model' | 'comparison' | 'portfolio' }) {
  const map: Record<typeof kind, { bg: string; label: string }> = {
    strategy:   { bg: 'bg-accent/15 text-accent',   label: '전략' },
    signal:     { bg: 'bg-purple-500/15 text-purple-500', label: '시그널' },
    model:      { bg: 'bg-success/15 text-success', label: '모델' },
    comparison: { bg: 'bg-error/15 text-error',     label: '비교' },
    portfolio:  { bg: 'bg-warning/15 text-warning', label: '포트' },
  };
  const { bg, label } = map[kind];
  return (
    <span className={`shrink-0 inline-flex items-center justify-center px-2 h-6 rounded-md text-[0.7rem] font-medium ${bg}`}>
      {label}
    </span>
  );
}

function StatIcon({ variant }: { variant: 'strategy' | 'signal' | 'model' | 'portfolio' | 'compare' }) {
  const common = { width: 16, height: 16, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', strokeWidth: 2, strokeLinecap: 'round', strokeLinejoin: 'round' } as const;
  if (variant === 'strategy') {
    return (
      <svg {...common}>
        <polyline points="3 17 9 11 13 15 21 7" />
        <polyline points="14 7 21 7 21 14" />
      </svg>
    );
  }
  if (variant === 'signal') {
    return (
      <svg {...common}>
        <path d="M3 12h4l3 8 4-16 3 8h4" />
      </svg>
    );
  }
  if (variant === 'model') {
    return (
      <svg {...common}>
        <circle cx="12" cy="12" r="3" />
        <circle cx="5" cy="6" r="2" />
        <circle cx="19" cy="6" r="2" />
        <circle cx="5" cy="18" r="2" />
        <circle cx="19" cy="18" r="2" />
      </svg>
    );
  }
  if (variant === 'portfolio') {
    return (
      <svg {...common}>
        <path d="M3 9.5L12 4l9 5.5" />
        <path d="M5 10v9a1 1 0 001 1h12a1 1 0 001-1v-9" />
      </svg>
    );
  }
  return (
    <svg {...common}>
      <rect x="3" y="4" width="7" height="16" rx="1" />
      <rect x="14" y="4" width="7" height="16" rx="1" />
    </svg>
  );
}
