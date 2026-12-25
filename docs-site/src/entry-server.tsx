import { StrictMode } from 'react'
import { renderToString } from 'react-dom/server'
import { App } from './App'
import { ALL_NAV_ITEMS, type SectionId } from './data/navigation'

export function renderPage(sectionId: SectionId): {
  html: string
  head: string
} {
  const item = ALL_NAV_ITEMS.find((n) => n.id === sectionId) ?? ALL_NAV_ITEMS[0]
  const title =
    sectionId === 'overview'
      ? 'rowguard-jpa Documentation — Read-Only JPA & SQL Data Integrity Scanner'
      : `${item.title} — rowguard-jpa Documentation`
  const description = item.shortDesc

  const html = renderToString(
    <StrictMode>
      <App initialSection={sectionId} />
    </StrictMode>,
  )

  const head = [
    `<title>${escapeHtml(title)}</title>`,
    `<meta name="description" content="${escapeHtml(description)}" />`,
    `<meta property="og:title" content="${escapeHtml(title)}" />`,
    `<meta property="og:description" content="${escapeHtml(description)}" />`,
    `<meta property="og:type" content="website" />`,
  ].join('\n    ')

  return { html, head }
}

function escapeHtml(text: string): string {
  return text
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
}
