import fs from 'node:fs/promises'
import path from 'node:path'
import { pathToFileURL } from 'node:url'

const ROOT_DIR = path.resolve(import.meta.dirname, '..')
const DIST_DIR = path.join(ROOT_DIR, 'dist')
const SSR_DIR = path.join(ROOT_DIR, 'dist-ssr')

const ROUTES = [
  { id: 'overview', slug: '' },
  { id: 'installation', slug: 'installation' },
  { id: 'quickstart', slug: 'quickstart' },
  { id: 'databases', slug: 'databases' },
  { id: 'rules', slug: 'rules' },
  { id: 'cli', slug: 'cli' },
  { id: 'configuration', slug: 'configuration' },
  { id: 'integrations', slug: 'integrations' },
  { id: 'workflows', slug: 'workflows' },
  { id: 'workarounds', slug: 'workarounds' },
  { id: 'security', slug: 'security' },
  { id: 'generator', slug: 'generator' },
]

const SITE_ORIGIN = 'https://xi11a.github.io/rowguard-jpa'

async function main() {
  const template = await fs.readFile(path.join(DIST_DIR, 'index.html'), 'utf-8')
  const serverEntryUrl = pathToFileURL(path.join(SSR_DIR, 'entry-server.js')).href
  const { renderPage } = await import(serverEntryUrl)

  for (const route of ROUTES) {
    const { html, head } = renderPage(route.id)
    const rendered = template
      .replace('<!--app-head-->', head)
      .replace('<!--app-html-->', html)

    const outPath = route.slug
      ? path.join(DIST_DIR, route.slug, 'index.html')
      : path.join(DIST_DIR, 'index.html')

    await fs.mkdir(path.dirname(outPath), { recursive: true })
    await fs.writeFile(outPath, rendered, 'utf-8')
    console.log(`Pre-rendered: ${path.relative(DIST_DIR, outPath)}`)
  }

  // Fallback 404.html for GitHub Pages static hosting
  const fallback = renderPage('overview')
  const fallbackHtml = template
    .replace('<!--app-head-->', fallback.head)
    .replace('<!--app-html-->', fallback.html)
  await fs.writeFile(path.join(DIST_DIR, '404.html'), fallbackHtml, 'utf-8')

  // Generate sitemap.xml and robots.txt for SEO
  const urls = ROUTES.map((r) => {
    const loc = r.slug ? `${SITE_ORIGIN}/${r.slug}/` : `${SITE_ORIGIN}/`
    return `  <url><loc>${loc}</loc></url>`
  }).join('\n')
  const sitemap = `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n${urls}\n</urlset>\n`
  await fs.writeFile(path.join(DIST_DIR, 'sitemap.xml'), sitemap, 'utf-8')
  await fs.writeFile(
    path.join(DIST_DIR, 'robots.txt'),
    `User-agent: *\nAllow: /\nSitemap: ${SITE_ORIGIN}/sitemap.xml\n`,
    'utf-8',
  )

  // Clean up temporary SSR bundle directory
  await fs.rm(SSR_DIR, { recursive: true, force: true })
}

main().catch((err) => {
  console.error(err)
  process.exit(1)
})
