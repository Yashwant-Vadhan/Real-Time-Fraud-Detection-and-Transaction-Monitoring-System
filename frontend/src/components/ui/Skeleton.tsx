export interface SkeletonProps {
  className?: string;
  label?: string;
}

export function Skeleton({ className = 'h-4 w-full', label }: SkeletonProps) {
  return (
    <div
      role={label ? 'status' : undefined}
      aria-busy={label ? true : undefined}
      aria-label={label}
      aria-hidden={label ? undefined : true}
      className={['skeleton-shimmer rounded-base', className].filter(Boolean).join(' ')}
    />
  );
}
