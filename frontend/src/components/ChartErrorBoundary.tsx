import { Component, type ReactNode } from 'react';

interface Props {
  children: ReactNode;
  fallback?: ReactNode;
  chartName?: string;
  /** true면 전체 결과 영역용 - 검은 화면 대신 안내 표시 */
  fullPage?: boolean;
}

interface State {
  hasError: boolean;
  error?: Error;
}

export class ChartErrorBoundary extends Component<Props, State> {
  constructor(props: Props) {
    super(props);
    this.state = { hasError: false };
  }

  static getDerivedStateFromError(error: Error): State {
    return { hasError: true, error };
  }

  componentDidCatch(error: Error, info: React.ErrorInfo) {
    console.error('ChartErrorBoundary:', error, info.componentStack);
  }

  render() {
    if (this.state.hasError && this.state.error) {
      return (
        this.props.fallback ?? (
          <div
            style={{
              padding: this.props.fullPage ? '2rem' : '1rem',
              background: 'var(--surface-hover)',
              borderRadius: 8,
              color: 'var(--error)',
              fontSize: this.props.fullPage ? '1rem' : '0.9rem',
            }}
          >
            <strong>{this.props.chartName ?? '차트'} 렌더링 실패</strong>
            <div style={{ marginTop: 8, color: 'var(--text-muted)' }}>
              {this.state.error.message}
            </div>
            <div style={{ marginTop: 12, fontSize: '0.85rem' }}>
              {this.props.fullPage
                ? '데이터가 많거나 브라우저 메모리 한계로 결과 표시에 실패했습니다. 기간을 줄이거나 높은 타임프레임(예: 일봉)을 사용해 보세요.'
                : '데이터가 너무 많거나 비정상 값이 포함되었을 수 있습니다.'}
            </div>
          </div>
        )
      );
    }
    return this.props.children;
  }
}
