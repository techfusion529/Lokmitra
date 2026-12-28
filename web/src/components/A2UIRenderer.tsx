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
      return '#34D399'
    case 'saffron':
      return '#FB923C'
    case 'danger':
      return '#F87171'
    case 'primary':
      return '#93C5FD'
    default:
      return '#E2E8F0'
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
                <p className="bg-white/[0.03] px-3.5 py-2 text-xs leading-relaxed text-slate-300">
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
              className="grid grid-cols-2 gap-x-4 gap-y-2.5 border-y border-white/10 py-2.5 sm:grid-cols-4"
            >
              {comp.items.map((kpi, kIdx) => (
                <div key={kIdx} className="min-w-0">
                  <div className="truncate text-[10px] uppercase tracking-wider text-slate-400">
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
              <div className="text-xs font-semibold text-slate-200">{comp.title}</div>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-[12px]">
                  <thead className="border-b border-white/12 text-[11px] text-slate-400">
                    <tr>
                      {comp.columns.map((col, cIdx) => (
                        <th key={cIdx} className="whitespace-nowrap py-1.5 pr-4 font-medium">
                          {col}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-white/[0.07] text-slate-200">
                    {comp.rows.map((row, rIdx) => (
                      <tr key={rIdx}>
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
              <span className="mr-1 text-[11px] font-medium text-slate-400">{comp.title}:</span>
              {comp.items.map((link, lIdx) => (
                <a
                  key={lIdx}
                  href={link.url}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1.5 rounded-full bg-sky-500/12 px-3 py-1 text-[11px] font-medium text-sky-200 no-underline transition hover:bg-sky-500/22"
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
                  className="inline-flex items-center gap-1 rounded-full bg-white/[0.06] px-3 py-1 text-[11px] font-medium text-slate-200 transition hover:bg-white/[0.12] cursor-pointer"
                >
                  <Sparkles className="h-3 w-3 text-[#FB923C]" />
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
