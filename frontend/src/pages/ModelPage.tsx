import { useState, useEffect, useMemo } from 'react';
import { api } from '../api';
import { useModelStore, newEmptyModel } from '../hooks/useModelStore';
import type { PortfolioModel } from '../hooks/useModelStore';
import { ModelBuilder } from '../components/model/ModelBuilder';
import { PortfolioPie } from '../components/model/PortfolioPie';
import { ModelBacktestRunner } from '../components/model/ModelBacktestRunner';

export function ModelPage() {
  const { models, upsertModel, removeModel } = useModelStore();
  const [editingModel, setEditingModel] = useState<PortfolioModel>(() => newEmptyModel());
  const [userStrategies, setUserStrategies] = useState<{ id: string; name: string }[]>([]);
  const [showBacktest, setShowBacktest] = useState(false);
  const [selectedSavedId, setSelectedSavedId] = useState<string | null>(null);

  useEffect(() => {
    api.getUserStrategies().then((list) => setUserStrategies(list.map((s) => ({ id: s.id, name: s.name })))).catch(() => {});
  }, []);

  const savedModels = useMemo(() => [...models].reverse(), [models]);

  const handleSave = () => {
    if (!editingModel.name.trim()) {
      alert('모델 이름을 입력하세요.');
      return;
    }
    const id = upsertModel(editingModel);
    setSelectedSavedId(id);
  };

  const handleLoad = (m: PortfolioModel) => {
    setEditingModel({ ...m });
    setSelectedSavedId(m.id);
    setShowBacktest(false);
  };

  const handleNew = () => {
    setEditingModel(newEmptyModel());
    setSelectedSavedId(null);
    setShowBacktest(false);
  };

  const isExistingModel = models.some((m) => m.id === editingModel.id);

  return (
    <div className="card">
      <h2>모델 생성</h2>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', marginBottom: '1rem' }}>
        주식·채권·현금 비중을 정하고 각 카테고리에 사용자 전략을 배분하여 포트폴리오 모델을 만들 수 있습니다.
        리밸런싱 주기마다 비중이 자동 복원되며, 매수 신호가 없는 전략 슬롯의 자본은 <strong>"주식 매수 대기 현금"</strong>으로 분리됩니다.
      </p>

      <div style={{ display: 'grid', gridTemplateColumns: 'minmax(0, 1fr) minmax(0, 1fr)', gap: 16, alignItems: 'flex-start' }}>
        {/* LEFT: Builder */}
        <div>
          <h4 style={{ marginTop: 0 }}>모델 구성</h4>
          <ModelBuilder
            model={editingModel}
            userStrategies={userStrategies}
            onChange={setEditingModel}
          />

          <div style={{ display: 'flex', gap: 8, marginTop: 12, flexWrap: 'wrap' }}>
            <button
              onClick={handleSave}
              style={{ background: 'var(--accent)', color: 'white', padding: '6px 14px', border: 'none', borderRadius: 6, fontWeight: 600 }}
            >
              {isExistingModel ? '모델 업데이트' : '모델 저장'}
            </button>
            <button
              onClick={handleNew}
              style={{ background: 'var(--surface-hover)', padding: '6px 14px', border: '1px solid var(--border)', borderRadius: 6 }}
            >
              새 모델
            </button>
            <button
              onClick={() => setShowBacktest((v) => !v)}
              style={{ background: showBacktest ? 'var(--success, #22c55e)' : 'var(--surface-hover)', color: showBacktest ? 'white' : 'inherit', padding: '6px 14px', border: '1px solid var(--border)', borderRadius: 6, marginLeft: 'auto' }}
            >
              {showBacktest ? '백테스트 닫기' : '백테스트 보기'}
            </button>
          </div>
        </div>

        {/* RIGHT: Pie + saved models */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
            <h4 style={{ margin: '0 0 8px' }}>
              포트폴리오 비중 미리보기
              {editingModel.name && <span style={{ color: 'var(--text-muted)', fontWeight: 400, fontSize: '0.85rem', marginLeft: 8 }}>({editingModel.name})</span>}
            </h4>
            <PortfolioPie model={editingModel} />
            <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', textAlign: 'center', marginTop: 4 }}>
              조각 위에 커서를 올리면 카테고리 내 상세 구성을 볼 수 있습니다.
            </div>
          </div>

          {savedModels.length > 0 && (
            <div style={{ background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
              <h4 style={{ margin: '0 0 8px', fontSize: '0.9rem' }}>저장된 모델 ({savedModels.length})</h4>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 4, maxHeight: 220, overflowY: 'auto' }}>
                {savedModels.map((m) => {
                  const active = selectedSavedId === m.id;
                  return (
                    <div
                      key={m.id}
                      style={{
                        display: 'flex', alignItems: 'center', gap: 8,
                        padding: '6px 8px', borderRadius: 6,
                        background: active ? 'var(--surface-hover)' : 'transparent',
                        cursor: 'pointer',
                      }}
                      onClick={() => handleLoad(m)}
                    >
                      <span style={{ fontWeight: active ? 600 : 400, fontSize: '0.9rem', flex: 1 }}>{m.name}</span>
                      <span style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>
                        {m.equityPct.toFixed(0)}/{m.bondPct.toFixed(0)}/{m.cashPct.toFixed(0)}
                      </span>
                      <button
                        onClick={(e) => { e.stopPropagation(); if (window.confirm(`'${m.name}' 모델을 삭제할까요?`)) removeModel(m.id); }}
                        style={{ padding: '2px 8px', fontSize: '0.75rem', background: 'var(--surface-hover)', border: '1px solid var(--border)', borderRadius: 4 }}
                      >
                        삭제
                      </button>
                    </div>
                  );
                })}
              </div>
            </div>
          )}
        </div>
      </div>

      {/* Backtest section */}
      {showBacktest && (
        <div style={{ marginTop: '1.5rem', paddingTop: '1rem', borderTop: '1px solid var(--border)' }}>
          <h3 style={{ marginTop: 0 }}>모델 백테스트</h3>
          <ModelBacktestRunner model={editingModel} />
        </div>
      )}
    </div>
  );
}
