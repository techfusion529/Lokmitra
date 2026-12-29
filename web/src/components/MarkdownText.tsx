import type { ReactNode } from 'react'

/**
 * Zero-dependency, XSS-safe Markdown renderer for Saarthi chat replies.
 * Handles headings, bullet/numbered lists, **bold**, *italic*, `code`, and http(s) links.
 * Safely degrades unclosed markers during token-by-token streaming.
 */
function renderInline(text: string, keyPrefix: string): ReactNode[] {
  const nodes: ReactNode[] = []
  // Match links [label](url), bold **...**, code `...`, or italic *...*
  const regex = /(\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)|\*\*([^*\n]+)\*\*|`([^`\n]+)`|(?<!\*)\*([^*\n]+)\*(?!\*))/g
  let lastIndex = 0
  let match: RegExpExecArray | null
  let partIdx = 0

  while ((match = regex.exec(text)) !== null) {
    if (match.index > lastIndex) {
      nodes.push(text.slice(lastIndex, match.index))
    }
    const key = `${keyPrefix}_${partIdx++}`
    if (match[2] && match[3]) {
      nodes.push(
        <a
          key={key}
          href={match[3]}
          target="_blank"
          rel="noreferrer"
          className="font-medium underline underline-offset-2 hover:opacity-80"
          style={{ color: 'var(--lm-primary)' }}
        >
          {match[2]}
        </a>,
      )
    } else if (match[4] !== undefined) {
      nodes.push(
        <strong key={key} className="font-semibold">
          {match[4]}
        </strong>,
      )
    } else if (match[5] !== undefined) {
      nodes.push(
        <code
          key={key}
          className="rounded px-1.5 py-0.5 font-mono text-[0.9em]"
          style={{ background: 'var(--lm-subsurface)' }}
        >
          {match[5]}
        </code>,
      )
    } else if (match[6] !== undefined) {
      nodes.push(
        <em key={key} className="italic">
          {match[6]}
        </em>,
      )
    }
    lastIndex = match.index + match[0].length
  }

  if (lastIndex < text.length) {
    nodes.push(text.slice(lastIndex))
  }
  return nodes
}

export function MarkdownText({
  text,
  className = '',
}: {
  text: string
  className?: string
}) {
  const lines = text.split('\n')
  const blocks: ReactNode[] = []
  let i = 0

  while (i < lines.length) {
    const raw = lines[i]
    const trimmed = raw.trim()

    if (!trimmed) {
      i++
      continue
    }

    // Heading (#, ##, ###)
    const headingMatch = trimmed.match(/^(#{1,3})\s+(.+)$/)
    if (headingMatch) {
      blocks.push(
        <div key={`h_${i}`} className="pt-1 font-bold tracking-tight" style={{ color: 'var(--lm-on-surface)' }}>
          {renderInline(headingMatch[2], `h_${i}`)}
        </div>,
      )
      i++
      continue
    }

    // Unordered list (- or *)
    if (/^[-*]\s+/.test(trimmed)) {
      const items: ReactNode[] = []
      while (i < lines.length && /^[-*]\s+/.test(lines[i].trim())) {
        const content = lines[i].trim().replace(/^[-*]\s+/, '')
        items.push(<li key={`ul_${i}`}>{renderInline(content, `ul_${i}`)}</li>)
        i++
      }
      blocks.push(
        <ul key={`ulg_${i}`} className="list-disc space-y-1 pl-5">
          {items}
        </ul>,
      )
      continue
    }

    // Ordered list (1. 2. ...)
    if (/^\d+\.\s+/.test(trimmed)) {
      const items: ReactNode[] = []
      while (i < lines.length && /^\d+\.\s+/.test(lines[i].trim())) {
        const content = lines[i].trim().replace(/^\d+\.\s+/, '')
        items.push(<li key={`ol_${i}`}>{renderInline(content, `ol_${i}`)}</li>)
        i++
      }
      blocks.push(
        <ol key={`olg_${i}`} className="list-decimal space-y-1 pl-5">
          {items}
        </ol>,
      )
      continue
    }

    // Paragraph (collapse consecutive plain lines)
    const paraLines: string[] = [raw]
    i++
    while (
      i < lines.length &&
      lines[i].trim() !== '' &&
      !/^(#{1,3})\s+/.test(lines[i].trim()) &&
      !/^[-*]\s+/.test(lines[i].trim()) &&
      !/^\d+\.\s+/.test(lines[i].trim())
    ) {
      paraLines.push(lines[i])
      i++
    }
    blocks.push(
      <p key={`p_${i}`} className="whitespace-pre-wrap">
        {paraLines.map((ln, idx) => (
          <span key={`pl_${i}_${idx}`}>
            {idx > 0 && '\n'}
            {renderInline(ln, `pl_${i}_${idx}`)}
          </span>
        ))}
      </p>,
    )
  }

  return (
    <div
      className={`space-y-2 text-[15px] leading-[1.68] ${className}`}
      style={{ color: 'var(--lm-on-surface)' }}
    >
      {blocks}
    </div>
  )
}
