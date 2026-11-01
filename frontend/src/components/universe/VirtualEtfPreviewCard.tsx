/**
 * VirtualEtfPreviewCard.tsx (보존용)
 *
 * 요구사항:
 * - Virtual ETF 미리보기 기능을 프론트에서 "완전히 제거"
 * - 단, 파일 자체는 삭제하지 않고 "나중에 복구 가능"하도록 남겨둘 것
 *
 * 처리 방식:
 * - 이 컴포넌트는 현재 앱에서 렌더링되지 않으며, 화면 출력도 하지 않도록 null 반환
 * - 과거 구현은 아래에 통째로 주석으로 보존(복구 시 참고)
 */
export function VirtualEtfPreviewCard() {
  return null;
}

/*
interface VirtualEtfPreviewCardProps {
  preview: VirtualEtfPreviewDto | null;
  loading?: boolean;
  error?: string | null;
}

export function VirtualEtfPreviewCard({ preview, loading, error }: VirtualEtfPreviewCardProps) {
  if (loading) {
    return (
      <div style={{ padding: 12, background: 'var(--surface-hover)', borderRadius: 8, fontSize: '0.9rem', color: 'var(--text-muted)' }}>
        미리보기 로딩 중...
      </div>
    );
  }
  if (error) {
    return (
      <div style={{
        padding: 12,
        background: 'var(--surface-hover)',
        border: '1px solid var(--border)',
        borderLeft: '3px solid #d29922',
        borderRadius: 8,
        fontSize: '0.9rem',
        color: 'inherit',
      }}>
        <strong style={{ color: '#d29922', marginRight: 6 }}>⚠️</strong>{error}
      </div>
    );
  }
  if (!preview) {
    return null;
  }

  const {
    displayName,
    constituents,
    basePrice,
    weighting,
    sector,
    industry,
    sourceType,
    constituentCount,
    selectionSummary,
    selectionBreakdown,
  } = preview as any;
  const count = constituentCount ?? constituents.length;
  const srcType = sourceType ?? (industry === 'ANY' ? 'SECTOR' : 'INDUSTRY');
  return (
    <div style={{ padding: 12, background: 'var(--surface-hover)', borderRadius: 8, fontSize: '0.9rem' }}>
      <strong style={{ display: 'block', marginBottom: 8 }}>Virtual ETF 미리보기</strong>
      {sector && (
        <div style={{ marginBottom: 6 }}>
          <strong>Universe:</strong>{' '}
          {sector} / {industry ?? 'ANY'} ({String(srcType).startsWith('SECTOR') ? 'Sector ETF' : 'Industry ETF'})
        </div>
      )}
      {selectionSummary && (
        <div style={{ marginBottom: 6 }}>
          <strong>선택 요약:</strong> {selectionSummary}
        </div>
      )}
      <div style={{ marginBottom: 6 }}><strong>sourceType:</strong> {srcType}</div>
      <div style={{ marginBottom: 6 }}><strong>이름:</strong> {displayName}</div>
      <div style={{ marginBottom: 6 }}><strong>시작 기준가:</strong> {basePrice}</div>
      <div style={{ marginBottom: 6 }}><strong>가중 방식:</strong> {weighting === 'EQUAL' ? '동일가중' : weighting}</div>
      <div style={{ marginBottom: 6 }}>
        <strong>포함 예정 종목 ({count}개):</strong>{' '}
        {constituents.join(', ')}
      </div>
      {Array.isArray(selectionBreakdown) && selectionBreakdown.length > 0 && (
        <div style={{ marginTop: 10 }}>
          <strong style={{ display: 'block', marginBottom: 6 }}>섹터별 구성 (breakdown)</strong>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            {selectionBreakdown.map((b: any, idx: number) => (
              <div
                key={`${b.sector ?? 'sector'}-${idx}`}
                style={{ padding: 10, borderRadius: 8, border: '1px solid var(--border, #ddd)', background: 'var(--surface)' }}
              >
                <div style={{ marginBottom: 4 }}>
                  <strong>{b.sector}</strong>
                  {b.capGroup ? <span style={{ color: 'var(--text-muted)' }}> (cap: {b.capGroup})</span> : null}
                </div>
                <div style={{ marginBottom: 4 }}>
                  <strong>industries:</strong> {(b.industries ?? []).join(', ')}
                </div>
                <div style={{ marginBottom: 4 }}>
                  <strong>matched:</strong> {b.matchedSymbolCount ?? 0}개
                </div>
                <div style={{ marginBottom: 4 }}>
                  <strong>sourceType:</strong> {b.sourceType}
                </div>
                {Array.isArray(b.warnings) && b.warnings.length > 0 && (
                  <div style={{ marginTop: 6, color: 'var(--warning, #856404)' }}>
                    <strong>warnings:</strong> {b.warnings.join(' | ')}
                  </div>
                )}
              </div>
            ))}
          </div>
        </div>
      )}
      <p style={{ margin: '8px 0 0', color: 'var(--text-muted)', fontSize: '0.85rem' }}>
        선택한 {String(srcType).startsWith('SECTOR') ? 'sector 전체의' : 'industry의'} 종목을 동일가중 수익률 평균으로 묶은 가상 ETF입니다.
      </p>
    </div>
  );
}
*/
