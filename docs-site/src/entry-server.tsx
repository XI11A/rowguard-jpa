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

  const ogImage = 'https://xi11a.github.io/rowguard-jpa/og-image.png'

  const head = [
    `<title>${escapeHtml(title)}</title>`,
    `<meta name="description" content="${escapeHtml(description)}" />`,
    `<meta property="og:title" content="${escapeHtml(title)}" />`,
    `<meta property="og:description" content="${escapeHtml(description)}" />`,
    `<meta property="og:type" content="website" />`,
    `<meta property="og:image" content="${ogImage}" />`,
    `<meta property="og:image:width" content="1280" />`,
    `<meta property="og:image:height" content="640" />`,
    `<meta name="twitter:card" content="summary_large_image" />`,
    `<meta name="twitter:image" content="${ogImage}" />`,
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
