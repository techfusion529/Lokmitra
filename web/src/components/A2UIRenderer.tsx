import { ExternalLink, Sparkles } from 'lucide-react'
import type { A2UIComponent, A2UISurface } from '../lib/api'
import { StatusBadge, type BadgeTone } from './UiPrimitives'

const IMAGE_PATHS: Record<string, string> = {
  agriculture: '/assets/schemes/agriculture.svg',
  healthcare: '/assets/schemes/healthcare.svg',
  education: '/assets/schemes/education.svg',
  social_security: '/assets/schemes/social_security.svg',
  women_child: '/assets/schemes/social_security.svg',
  housing: '/assets/schemes/agriculture.svg',
  general: '/assets/schemes/healthcare.svg',
}

function kpiValueColor(tone: string): string {
  switch (tone) {
    case 'verified':
      return 'var(--lm-verified-fg)'
    case 'saffron':
      return 'var(--lm-saffron-fg)'
    case 'danger':
      return 'var(--lm-danger-fg)'
    case 'primary':
      return '#3B82F6'
    default:
      return 'var(--lm-on-surface)'
  }
}

export function A2UIRenderer({
  surface,
  onSuggestionClick,
}: {
  surface: A2UISurface
  onSuggestionClick: (text: string) => void
}) {
  if (!surface?.components?.length) return null

  return (
    <div className="mt-3 space-y-3.5">
      {surface.components.map((comp: A2UIComponent, idx: number) => {
        if (comp.type === 'image') {
          const imgSrc = IMAGE_PATHS[comp.image_key] || IMAGE_PATHS.general
          return (
            <div key={idx} className="overflow-hidden rounded-2xl">
              <div className="relative h-[96px] w-full overflow-hidden sm:h-[112px]">
                <img src={imgSrc} alt={comp.title} className="h-full w-full object-cover" />
                <div className="absolute inset-0 bg-gradient-to-t from-[#060C1A]/90 via-[#060C1A]/35 to-transparent" />
                <div className="absolute bottom-2.5 left-3.5 right-3.5 flex items-end justify-between gap-2">
                  <div className="min-w-0">
                    <div className="truncate text-sm font-bold text-white">{comp.title}</div>
                    <div className="truncate text-[11px] text-slate-300">{comp.subtitle}</div>
                  </div>
                  <StatusBadge text={comp.badge} tone="saffron" />
                </div>
              </div>
              {comp.summary && (
                <p
                  className="px-3.5 py-2 text-xs leading-relaxed"
                  style={{ background: 'var(--lm-subsurface)', color: 'var(--lm-on-surface-variant)' }}
                >
                  {comp.summary}
                </p>
              )}
            </div>
          )
        }

        if (comp.type === 'kpi_row') {
          return (
            <div
              key={idx}
              className="grid grid-cols-2 gap-x-4 gap-y-2.5 py-2.5 sm:grid-cols-4"
              style={{ borderTop: '1px solid var(--lm-outline-variant)', borderBottom: '1px solid var(--lm-outline-variant)' }}
            >
              {comp.items.map((kpi, kIdx) => (
                <div key={kIdx} className="min-w-0">
                  <div
                    className="truncate text-[10px] uppercase tracking-wider"
                    style={{ color: 'var(--lm-on-surface-muted)' }}
                  >
                    {kpi.label}
                  </div>
                  <div
                    className="mt-0.5 truncate text-[13px] font-semibold"
                    style={{ color: kpiValueColor(kpi.tone) }}
                  >
                    {kpi.value}
                  </div>
                </div>
              ))}
            </div>
          )
        }

        if (comp.type === 'table') {
          return (
            <div key={idx} className="space-y-1.5">
              <div className="text-xs font-semibold" style={{ color: 'var(--lm-on-surface)' }}>
                {comp.title}
              </div>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-[12px]">
                  <thead
                    className="text-[11px]"
                    style={{
                      borderBottom: '1px solid var(--lm-outline)',
                      color: 'var(--lm-on-surface-muted)',
                    }}
                  >
                    <tr>
                      {comp.columns.map((col, cIdx) => (
                        <th key={cIdx} className="whitespace-nowrap py-1.5 pr-4 font-medium">
                          {col}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody style={{ color: 'var(--lm-on-surface)' }}>
                    {comp.rows.map((row, rIdx) => (
                      <tr key={rIdx} style={{ borderBottom: '1px solid var(--lm-outline-variant)' }}>
                        {row.map((cell, cellIdx) => {
                          const isStatusCol =
                            cellIdx === row.length - 1 &&
                            comp.columns[cellIdx]?.toLowerCase() === 'status'
                          const tone: BadgeTone =
                            cell.toLowerCase().includes('digilocker') ||
                            cell.toLowerCase() === 'verified'
                              ? 'verified'
                              : cell.toLowerCase().includes('correction')
                              ? 'danger'
                              : cell.toLowerCase().includes('user')
                              ? 'primary'
                              : 'saffron'
                          return (
                            <td key={cellIdx} className="py-2 pr-4 align-top">
                              {isStatusCol ? <StatusBadge text={cell} tone={tone} /> : cell}
                            </td>
                          )
                        })}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )
        }

        if (comp.type === 'links') {
          return (
            <div key={idx} className="flex flex-wrap items-center gap-2">
              <span className="mr-1 text-[11px] font-medium" style={{ color: 'var(--lm-on-surface-muted)' }}>
                {comp.title}:
              </span>
              {comp.items.map((link, lIdx) => (
                <a
                  key={lIdx}
                  href={link.url}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-[11px] font-medium no-underline transition hover:opacity-85"
                  style={{
                    background: 'var(--lm-primary-container)',
                    color: 'var(--lm-on-primary-container)',
                    border: '1px solid var(--lm-outline-variant)',
                  }}
                >
                  <span className="truncate max-w-[200px]">{link.label}</span>
                  <ExternalLink className="h-3 w-3 shrink-0 opacity-80" />
                </a>
              ))}
            </div>
          )
        }

        if (comp.type === 'suggestions') {
          return (
            <div key={idx} className="flex flex-wrap gap-1.5 pt-0.5">
              {comp.items.map((s, sIdx) => (
                <button
                  key={sIdx}
                  type="button"
                  onClick={() => onSuggestionClick(s)}
                  className="inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-[12px] font-medium transition hover:opacity-85 cursor-pointer"
                  style={{
                    background: 'var(--lm-subsurface)',
                    border: '1px solid var(--lm-outline)',
                    color: 'var(--lm-on-surface)',
                  }}
                >
                  <Sparkles className="h-3.5 w-3.5 shrink-0" style={{ color: 'var(--lm-primary)' }} />
                  <span>{s}</span>
                </button>
              ))}
            </div>
          )
        }

        return null
      })}
    </div>
  )
}
