import { useEffect, useRef, useState } from 'react';

interface Props {
  value: number;
  duration?: number; // ms
  decimals?: number;
  suffix?: string;
  prefix?: string;
  className?: string;
}

/**
 * 숫자가 변경되면 부드럽게 카운트업/다운 애니메이션.
 */
export function AnimatedNumber({
  value,
  duration = 600,
  decimals = 0,
  suffix = '',
  prefix = '',
  className,
}: Props) {
  const [display, setDisplay] = useState(value);
  const fromRef = useRef(value);
  const startRef = useRef<number>(0);
  const rafRef = useRef<number>(0);

  useEffect(() => {
    cancelAnimationFrame(rafRef.current);
    fromRef.current = display;
    startRef.current = performance.now();
    const from = fromRef.current;
    const to = value;
    const animate = (t: number) => {
      const elapsed = t - startRef.current;
      const p = Math.min(1, elapsed / duration);
      // ease-out cubic
      const eased = 1 - Math.pow(1 - p, 3);
      setDisplay(from + (to - from) * eased);
      if (p < 1) rafRef.current = requestAnimationFrame(animate);
    };
    rafRef.current = requestAnimationFrame(animate);
    return () => cancelAnimationFrame(rafRef.current);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [value, duration]);

  const formatted =
    decimals === 0
      ? Math.round(display).toLocaleString('ko-KR')
      : display.toLocaleString('ko-KR', {
          minimumFractionDigits: decimals,
          maximumFractionDigits: decimals,
        });

  return (
    <span className={className}>
      {prefix}
      {formatted}
      {suffix}
    </span>
  );
}
