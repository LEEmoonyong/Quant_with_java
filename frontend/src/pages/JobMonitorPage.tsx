import { useState, useEffect } from 'react';
import { api } from '../api';
import { ProgressBar } from '../components/ProgressBar';
import type { JobStatusResponseDto } from '../types';

export function JobMonitorPage() {
  const [jobId, setJobId] = useState('');
  const [job, setJob] = useState<JobStatusResponseDto | null>(null);
  const [result, setResult] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const fetchStatus = async () => {
    if (!jobId.trim()) return;
    setLoading(true);
    setError(null);
    try {
      const status = await api.getJobStatus(jobId.trim());
      setJob(status);
      if (status.status === 'COMPLETED') {
        const r = await api.getJobResult(jobId.trim());
        setResult(JSON.stringify(r, null, 2));
      } else if (status.status === 'FAILED') {
        const err = await api.getJobError(jobId.trim()).catch(() => ({ message: '알 수 없음' }));
        setError(err.message);
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : '오류');
      setJob(null);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (!jobId.trim()) return;
    const t = setInterval(() => {
      api.getJobStatus(jobId.trim()).then((status) => {
        setJob(status);
        if (status.status === 'COMPLETED') {
          setError(null);
          api.getJobResult(jobId.trim()).then(setResult).catch(() => {});
        } else if (status.status === 'FAILED') {
          setResult(null);
          api.getJobError(jobId.trim()).then((e) => setError(e.message)).catch(() => setError('실패 로그 없음'));
        } else {
          setResult(null);
          setError(null);
        }
      }).catch(() => {});
    }, 2000);
    return () => clearInterval(t);
  }, [jobId]);

  return (
    <div className="card">
      <h2>Job 상태 조회</h2>
      <div style={{ display: 'flex', gap: '0.5rem', marginBottom: '1rem' }}>
        <input
          placeholder="Job ID"
          value={jobId}
          onChange={(e) => setJobId(e.target.value)}
          style={{ flex: 1, minWidth: 200 }}
        />
        <button onClick={fetchStatus} disabled={loading || !jobId.trim()} style={{ background: 'var(--accent)', color: 'white' }}>
          조회
        </button>
      </div>
      {job && (
        <div style={{ padding: '1rem', background: 'var(--surface-hover)', borderRadius: 8, marginBottom: '1rem' }}>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(2, 1fr)', gap: '0.5rem', fontSize: '0.9rem' }}>
            <div>상태</div>
            <div style={{ fontWeight: 600 }}>{job.status}</div>
            <div>유형</div>
            <div>{job.type}</div>
            <div>생성</div>
            <div>{new Date(job.createdAt).toLocaleString()}</div>
            {job.completedAt && (
              <>
                <div>완료</div>
                <div>{new Date(job.completedAt).toLocaleString()}</div>
              </>
            )}
          </div>
          <div style={{ marginTop: '0.75rem' }}>
            <ProgressBar progress={job.progress} status={job.status} />
          </div>
        </div>
      )}
      {error && <pre style={{ background: 'var(--bg)', padding: '1rem', borderRadius: 8, overflow: 'auto', fontSize: '0.8rem', color: 'var(--error)' }}>{error}</pre>}
      {result && (
        <div style={{ marginTop: '1rem' }}>
          <h3>결과</h3>
          <pre style={{ background: 'var(--bg)', padding: '1rem', borderRadius: 8, overflow: 'auto', fontSize: '0.8rem' }}>
            {result}
          </pre>
        </div>
      )}
    </div>
  );
}
