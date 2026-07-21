/**
 * Post-build blog prerender for SPA SEO.
 *
 * Reads dist/index.html, fetches published posts from the public API, then writes:
 *   - dist/blog/index.html
 *   - dist/blog/{slug}/index.html  (meta + crawler-visible article body)
 *   - dist/sitemap.xml
 *   - dist/robots.txt
 *
 * Env:
 *   PRERENDER_API_BASE_URL  e.g. http://localhost:8080/api  (default)
 *   PRERENDER_SITE_URL      e.g. https://ventourkids.example.com  (default http://localhost:5173)
 *   PRERENDER_SKIP=1        skip entirely (useful when API is unavailable)
 */
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const webRoot = path.resolve(__dirname, '..')
const distDir = path.join(webRoot, 'dist')

const apiBase = (process.env.PRERENDER_API_BASE_URL || process.env.VITE_API_BASE_URL || 'http://localhost:8080/api')
  .replace(/\/$/, '')
const siteUrl = (process.env.PRERENDER_SITE_URL || 'http://localhost:5173').replace(/\/$/, '')

const CATEGORIES = {
  NEWS: 'Tin tức',
  ANNOUNCEMENT: 'Thông báo',
  POLICY_UPDATE: 'Cập nhật chính sách',
  TOUR_STORY: 'Câu chuyện hành trình',
}

function escapeHtml(value = '') {
  return String(value)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;')
}

function absoluteUrl(url = '') {
  if (!url) return ''
  if (/^https?:\/\//i.test(url)) return url
  if (url.startsWith('/')) return `${siteUrl}${url}`
  return url
}

function formatDateVi(value) {
  if (!value) return ''
  return new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: 'long',
    year: 'numeric',
  }).format(new Date(value))
}

function injectHead(html, headSnippet) {
  if (html.includes('</head>')) {
    return html.replace('</head>', `${headSnippet}\n  </head>`)
  }
  return `${headSnippet}\n${html}`
}

function injectRoot(html, bodyHtml) {
  return html.replace(
    /<div id="root"><\/div>/,
    `<div id="root">\n${bodyHtml}\n    </div>`,
  )
}

function setLangVi(html) {
  return html.replace(/<html\s+lang="[^"]*"/i, '<html lang="vi"')
}

function buildMetaHead({ title, description, canonical, type = 'website', image, jsonLd }) {
  const lines = [
    `<title>${escapeHtml(title)}</title>`,
    `<meta name="description" content="${escapeHtml(description)}" />`,
    `<link rel="canonical" href="${escapeHtml(canonical)}" />`,
    `<meta property="og:title" content="${escapeHtml(title)}" />`,
    `<meta property="og:description" content="${escapeHtml(description)}" />`,
    `<meta property="og:type" content="${escapeHtml(type)}" />`,
    `<meta property="og:url" content="${escapeHtml(canonical)}" />`,
    `<meta name="twitter:card" content="summary_large_image" />`,
  ]
  if (image) {
    lines.push(`<meta property="og:image" content="${escapeHtml(image)}" />`)
  }
  if (jsonLd) {
    lines.push(
      `<script type="application/ld+json">${JSON.stringify(jsonLd).replace(/</g, '\\u003c')}</script>`,
    )
  }
  return lines.map((line) => `    ${line}`).join('\n')
}

function renderListBody(posts) {
  const items = posts
    .map((post) => {
      const href = `/blog/${encodeURIComponent(post.slug)}`
      return `      <li>
        <a href="${escapeHtml(href)}">${escapeHtml(post.title)}</a>
        <p>${escapeHtml(post.excerpt || '')}</p>
      </li>`
    })
    .join('\n')

  return `    <main data-prerender="blog-list">
      <h1>Tin tức, thông báo và câu chuyện hành trình</h1>
      <p>Theo dõi thông tin vận hành, chính sách an toàn và những kinh nghiệm hữu ích cho chuyến đi của nhà trường.</p>
      <ul>
${items || '        <li>Chưa có bài viết công khai.</li>'}
      </ul>
    </main>`
}

function renderDetailBody(post) {
  const category = CATEGORIES[post.category] ?? post.category
  const cover = absoluteUrl(post.coverImageUrl)
  return `    <article data-prerender="blog-detail">
      <nav aria-label="Breadcrumb">
        <a href="/blog">Tin tức</a> / <span>${escapeHtml(category)}</span>
      </nav>
      <header>
        <p>${escapeHtml(category)}</p>
        <h1>${escapeHtml(post.title)}</h1>
        <p>${escapeHtml(post.excerpt || '')}</p>
        <p>${escapeHtml(post.authorName || '')} · ${escapeHtml(formatDateVi(post.publishedAt))}</p>
      </header>
      ${cover ? `<img src="${escapeHtml(cover)}" alt="${escapeHtml(`Ảnh đại diện: ${post.title}`)}" />` : ''}
      <div class="blog-content">
${post.content || ''}
      </div>
      <p><a href="/blog">← Quay lại danh sách tin tức</a></p>
    </article>`
}

function buildSitemap(posts) {
  const today = new Date().toISOString().slice(0, 10)
  const urls = [
    { loc: `${siteUrl}/blog`, lastmod: today, changefreq: 'daily', priority: '0.8' },
    ...posts.map((post) => ({
      loc: `${siteUrl}/blog/${encodeURIComponent(post.slug)}`,
      lastmod: (post.updatedAt || post.publishedAt || today).toString().slice(0, 10),
      changefreq: 'weekly',
      priority: '0.7',
    })),
  ]

  const body = urls
    .map(
      (entry) => `  <url>
    <loc>${escapeHtml(entry.loc)}</loc>
    <lastmod>${escapeHtml(entry.lastmod)}</lastmod>
    <changefreq>${entry.changefreq}</changefreq>
    <priority>${entry.priority}</priority>
  </url>`,
    )
    .join('\n')

  return `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
${body}
</urlset>
`
}

function buildRobots() {
  return `User-agent: *
Allow: /

Disallow: /management/
Disallow: /login
Disallow: /school-rep/

Sitemap: ${siteUrl}/sitemap.xml
`
}

async function fetchPublishedPosts() {
  const url = `${apiBase}/v1/public/blog-posts`
  const response = await fetch(url, {
    headers: { Accept: 'application/json' },
  })
  if (!response.ok) {
    throw new Error(`GET ${url} → HTTP ${response.status}`)
  }
  const body = await response.json()
  if (!body?.success) {
    throw new Error(body?.message || 'API returned success=false')
  }
  return Array.isArray(body.data) ? body.data : []
}

async function writePage(relativeDir, html) {
  const dir = path.join(distDir, relativeDir)
  await mkdir(dir, { recursive: true })
  await writeFile(path.join(dir, 'index.html'), html, 'utf8')
}

async function main() {
  if (process.env.PRERENDER_SKIP === '1') {
    console.log('[prerender-blog] Skipped (PRERENDER_SKIP=1).')
    return
  }

  let template
  try {
    template = await readFile(path.join(distDir, 'index.html'), 'utf8')
  } catch {
    console.warn('[prerender-blog] dist/index.html missing — run vite build first. Skipping.')
    return
  }

  let posts = []
  try {
    posts = await fetchPublishedPosts()
    console.log(`[prerender-blog] Fetched ${posts.length} published post(s) from ${apiBase}`)
  } catch (error) {
    console.warn(`[prerender-blog] API unavailable (${error.message}). Writing list shell + empty sitemap only.`)
  }

  const listTitle = 'Tin tức & thông báo | VentourKids'
  const listDescription =
    'Tin tức, thông báo vận hành, cập nhật chính sách và câu chuyện tour từ VentourKids.'
  const listCanonical = `${siteUrl}/blog`
  let listHtml = setLangVi(template)
  listHtml = injectHead(
    listHtml,
    buildMetaHead({
      title: listTitle,
      description: listDescription,
      canonical: listCanonical,
      type: 'website',
      jsonLd: {
        '@context': 'https://schema.org',
        '@type': 'CollectionPage',
        name: listTitle,
        description: listDescription,
        url: listCanonical,
      },
    }),
  )
  listHtml = injectRoot(listHtml, renderListBody(posts))
  // Drop the default <title> from Vite so our injected title wins for crawlers that take the first one.
  listHtml = listHtml.replace(/<title>ventourkid-web<\/title>\s*/i, '')
  await writePage('blog', listHtml)

  for (const post of posts) {
    const title = `${post.title} | VentourKids`
    const canonical = `${siteUrl}/blog/${encodeURIComponent(post.slug)}`
    const image = absoluteUrl(post.coverImageUrl)
    let detailHtml = setLangVi(template)
    detailHtml = injectHead(
      detailHtml,
      buildMetaHead({
        title,
        description: post.excerpt || listDescription,
        canonical,
        type: 'article',
        image,
        jsonLd: {
          '@context': 'https://schema.org',
          '@type': 'BlogPosting',
          headline: post.title,
          description: post.excerpt,
          image: image || undefined,
          datePublished: post.publishedAt,
          dateModified: post.updatedAt,
          author: { '@type': 'Person', name: post.authorName },
          publisher: { '@type': 'Organization', name: 'VentourKids' },
          mainEntityOfPage: canonical,
        },
      }),
    )
    detailHtml = injectRoot(detailHtml, renderDetailBody(post))
    detailHtml = detailHtml.replace(/<title>ventourkid-web<\/title>\s*/i, '')
    await writePage(path.join('blog', post.slug), detailHtml)
  }

  await writeFile(path.join(distDir, 'sitemap.xml'), buildSitemap(posts), 'utf8')
  await writeFile(path.join(distDir, 'robots.txt'), buildRobots(), 'utf8')

  console.log(
    `[prerender-blog] Wrote blog/${posts.length} detail page(s), sitemap.xml, robots.txt → ${distDir}`,
  )
}

main().catch((error) => {
  console.error('[prerender-blog] Failed:', error)
  process.exitCode = 1
})
