interface SkeletonProps {
  width?: number | string;
  height?: number | string;
  className?: string;
  rounded?: 'sm' | 'md' | 'lg' | 'full';
}

export function Skeleton({
  width = '100%',
  height = 16,
  className = '',
  rounded = 'md',
}: SkeletonProps) {
  const radiusMap = { sm: 4, md: 6, lg: 10, full: 999 };
  return (
    <div
      className={`skeleton ${className}`}
      style={{
        width,
        height,
        borderRadius: radiusMap[rounded],
      }}
    />
  );
}

export function SkeletonCard({ lines = 3 }: { lines?: number }) {
  return (
    <div className="card flex flex-col gap-3">
      <Skeleton height={20} width="40%" />
      {Array.from({ length: lines }).map((_, i) => (
        <Skeleton key={i} height={14} width={`${100 - i * 10}%`} />
      ))}
    </div>
  );
}
