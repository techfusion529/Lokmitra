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

function kpiToneColor(tone: string): { bg: string; fg: string } {
  switch (tone) {
    case 'verified':
      return { bg: 'rgba(13,59,42,0.8)', fg: '#34D399' }
    case 'saffron':
      return { bg: 'rgba(67,35,12,0.85)', fg: '#FB923C' }
    case 'danger':
      return { bg: 'rgba(66,24,30,0.85)', fg: '#F87171' }
    case 'primary':
      return { bg: 'rgba(30,53,102,0.85)', fg: '#93C5FD' }
    default:
      return { bg: 'rgba(16,29,56,0.85)', fg: '#CBD5E1' }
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
    <div className="mt-2.5 space-y-2.5">
      {surface.components.map((comp: A2UIComponent, idx: number) => {
        if (comp.type === 'image') {
          const imgSrc = IMAGE_PATHS[comp.image_key] || IMAGE_PATHS.general
          return (
            <div
              key={idx}
              className="overflow-hidden rounded-[14px] border border-white/15 bg-[#0B1429]/90"
            >
              <div className="relative h-[96px] w-full overflow-hidden sm:h-[112px]">
                <img src={imgSrc} alt={comp.title} className="h-full w-full object-cover" />
                <div className="absolute inset-0 bg-gradient-to-t from-[#060C1A]/90 via-[#060C1A]/35 to-transparent" />
                <div className="absolute bottom-2.5 left-3 right-3 flex items-end justify-between gap-2">
                  <div className="min-w-0">
                    <div className="truncate text-sm font-bold text-white">{comp.title}</div>
                    <div className="truncate text-[11px] text-slate-300">{comp.subtitle}</div>
                  </div>
                  <StatusBadge text={comp.badge} tone="saffron" />
                </div>
              </div>
              {comp.summary && (
                <p className="px-3 py-2 text-xs leading-relaxed text-slate-200">{comp.summary}</p>
              )}
            </div>
          )
        }

        if (comp.type === 'kpi_row') {
          return (
            <div key={idx} className="grid grid-cols-2 gap-2 sm:grid-cols-4">
              {comp.items.map((kpi, kIdx) => {
                const c = kpiToneColor(kpi.tone)
                return (
                  <div
                    key={kIdx}
                    className="rounded-[12px] border border-white/10 px-2.5 py-2"
                    style={{ background: c.bg }}
                  >
                    <div className="truncate text-[10px] uppercase tracking-wide text-slate-300/85">
                      {kpi.label}
                    </div>
                    <div className="mt-0.5 truncate text-xs font-bold sm:text-[13px]" style={{ color: c.fg }}>
                      {kpi.value}
                    </div>
                  </div>
                )
              })}
            </div>
          )
        }

        if (comp.type === 'table') {
          return (
            <div
              key={idx}
              className="overflow-hidden rounded-[12px] border border-white/12 bg-[#0B1429]/85"
            >
              <div className="border-b border-white/10 px-3 py-2 text-xs font-semibold text-slate-100">
                {comp.title}
              </div>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-[11px]">
                  <thead className="bg-white/5 text-slate-300">
                    <tr>
                      {comp.columns.map((col, cIdx) => (
                        <th key={cIdx} className="whitespace-nowrap px-3 py-1.5 font-semibold">
                          {col}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-white/8 text-slate-200">
                    {comp.rows.map((row, rIdx) => (
                      <tr key={rIdx}>
                        {row.map((cell, cellIdx) => {
                          const isStatusCol = cellIdx === row.length - 1 && comp.columns[cellIdx]?.toLowerCase() === 'status'
                          const tone: BadgeTone = cell.toLowerCase().includes('digilocker') || cell.toLowerCase() === 'verified'
                            ? 'verified'
                            : cell.toLowerCase().includes('correction')
                            ? 'danger'
                            : cell.toLowerCase().includes('user')
                            ? 'primary'
                            : 'saffron'
                          return (
                            <td key={cellIdx} className="px-3 py-2 align-top">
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
            <div key={idx} className="space-y-1.5">
              <div className="text-[11px] font-semibold text-slate-300">{comp.title}</div>
              <div className="grid gap-1.5 sm:grid-cols-2">
                {comp.items.map((link, lIdx) => (
                  <a
                    key={lIdx}
                    href={link.url}
                    target="_blank"
                    rel="noreferrer"
                    className="flex items-center justify-between gap-2 rounded-[10px] border border-sky-400/25 bg-sky-500/10 px-3 py-2 text-xs text-sky-200 no-underline transition hover:bg-sky-500/20"
                  >
                    <div className="min-w-0">
                      <div className="truncate font-semibold">{link.label}</div>
                      {link.meta && <div className="truncate text-[10px] text-sky-300/75">{link.meta}</div>}
                    </div>
                    <ExternalLink className="h-3.5 w-3.5 shrink-0" />
                  </a>
                ))}
              </div>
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
                  className="inline-flex items-center gap-1 rounded-full border border-white/15 bg-white/5 px-2.5 py-1 text-[11px] font-medium text-slate-200 transition hover:bg-white/12 cursor-pointer"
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
      <div className="text-[10px] text-slate-400/80">
        Rendered via {surface.version} · {surface.agent_name}
      </div>
    </div>
  )
}
