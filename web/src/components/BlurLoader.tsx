import type { ReactNode } from 'react'
import { Loader2 } from 'lucide-react'

export function BlurLoadingBox({
  loading,
  label,
  children,
}: {
  loading: boolean
  label?: string
  children: ReactNode
}) {
  return (
    <div className="relative w-full min-w-0 max-w-full">
      <div
        className={
          loading
            ? 'pointer-events-none select-none blur-[8px] opacity-55 transition-all duration-200'
            : 'transition-all duration-200'
        }
      >
        {children}
      </div>
      {loading && (
        <div
          className="absolute inset-0 z-10 flex items-center justify-center rounded-[14px] lm-shimmer"
          style={{ backgroundColor: 'var(--lm-blur-scrim)' }}
        >
          {label && (
            <div
              className="flex items-center gap-2 rounded-full px-4 py-2 text-xs font-medium shadow-md"
              style={{
                background: 'var(--lm-surface)',
                border: '1px solid var(--lm-outline)',
                color: 'var(--lm-on-surface)',
              }}
            >
              <Loader2 className="h-4 w-4 animate-spin" style={{ color: 'var(--lm-primary)' }} />
              <span>{label}</span>
            </div>
          )}
        </div>
      )}
    </div>
  )
}

export function ShimmerCard({ lines = 3 }: { lines?: number }) {
  return (
    <div className="lm-card space-y-3 p-4">
      <div className="flex items-center gap-3">
        <div className="lm-shimmer h-8 w-8 rounded-full" />
        <div className="lm-shimmer h-4 flex-1 rounded" />
        <div className="lm-shimmer h-5 w-16 rounded-full" />
      </div>
      {Array.from({ length: lines }).map((_, idx) => (
        <div
          key={idx}
          className={`lm-shimmer h-3 rounded ${idx === lines - 1 ? 'w-3/5' : 'w-11/12'}`}
        />
      ))}
    </div>
  )
}

export function ShimmerScreenSkeleton({ cardCount = 4 }: { cardCount?: number }) {
  return (
    <div className="grid gap-3 md:grid-cols-2">
      {Array.from({ length: cardCount }).map((_, idx) => (
        <ShimmerCard key={idx} lines={idx === 0 ? 2 : 3} />
      ))}
    </div>
  )
}
