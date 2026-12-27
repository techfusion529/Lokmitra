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
    <div className="relative">
      <div className={loading ? 'pointer-events-none select-none blur-[6px] opacity-60 transition-all duration-200' : 'transition-all duration-200'}>
        {children}
      </div>
      {loading && (
        <div className="absolute inset-0 z-10 flex items-center justify-center rounded-2xl bg-slate-900/20">
          {label && (
            <div className="flex items-center gap-2 rounded-full border border-slate-600/50 bg-slate-900/90 px-4 py-2 text-xs font-medium text-slate-100 shadow-lg">
              <Loader2 className="h-4 w-4 animate-spin text-sky-400" />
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
    <div className="glass-card space-y-3 p-4">
      <div className="flex items-center gap-3">
        <div className="shimmer-block h-8 w-8 rounded-full" />
        <div className="shimmer-block h-4 flex-1 rounded" />
        <div className="shimmer-block h-5 w-16 rounded-full" />
      </div>
      {Array.from({ length: lines }).map((_, idx) => (
        <div
          key={idx}
          className={`shimmer-block h-3 rounded ${idx === lines - 1 ? 'w-3/5' : 'w-11/12'}`}
        />
      ))}
    </div>
  )
}
