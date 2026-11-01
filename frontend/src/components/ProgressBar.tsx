interface Props {
  progress: number;
  status: string;
}

export function ProgressBar({ progress, status }: Props) {
  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 4, fontSize: '0.85rem' }}>
        <span>{status}</span>
        <span>{progress}%</span>
      </div>
      <div
        style={{
          height: 8,
          background: 'var(--surface-hover)',
          borderRadius: 4,
          overflow: 'hidden',
        }}
      >
        <div
          style={{
            width: `${progress}%`,
            height: '100%',
            background: 'var(--accent)',
            transition: 'width 0.3s ease',
          }}
        />
      </div>
    </div>
  );
}
