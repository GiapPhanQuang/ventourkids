import { useEffect, useState } from 'react'
import { CalendarDays, Clock3, Newspaper, UserRound } from 'lucide-react'
import { Link, useParams } from 'react-router-dom'

import PublicShell from '../../tourpackage/components/PublicShell'
import { getPublishedPost } from '../api/blogApi'
import { BLOG_CATEGORIES, formatBlogDate, readingMinutes, resolveBlogMediaUrl } from '../blogConfig'

function upsertMeta(selector, attributes, content) {
  let element = document.head.querySelector(selector)
  if (!element) {
    element = document.createElement('meta')
    Object.entries(attributes).forEach(([key, value]) => element.setAttribute(key, value))
    document.head.appendChild(element)
  }
  element.setAttribute('content', content)
}

function PublicBlogDetailPage() {
  const { slug } = useParams()
  const [post, setPost] = useState(null)
  const [loading, setLoading] = useState(true)
  const [notFound, setNotFound] = useState(false)

  useEffect(() => {
    getPublishedPost(slug)
      .then((data) => {
        setPost(data)
        setNotFound(false)
      })
      .catch(() => setNotFound(true))
      .finally(() => setLoading(false))
  }, [slug])

  useEffect(() => {
    if (!post) return undefined
    const title = `${post.title} | VentourKids`
    const canonicalUrl = `${window.location.origin}/blog/${post.slug}`
    document.title = title
    upsertMeta('meta[name="description"]', { name: 'description' }, post.excerpt)
    upsertMeta('meta[property="og:title"]', { property: 'og:title' }, title)
    upsertMeta('meta[property="og:description"]', { property: 'og:description' }, post.excerpt)
    upsertMeta('meta[property="og:type"]', { property: 'og:type' }, 'article')
    upsertMeta('meta[property="og:url"]', { property: 'og:url' }, canonicalUrl)
    if (post.coverImageUrl) {
      upsertMeta('meta[property="og:image"]', { property: 'og:image' }, resolveBlogMediaUrl(post.coverImageUrl))
    }

    let canonical = document.head.querySelector('link[rel="canonical"]')
    if (!canonical) {
      canonical = document.createElement('link')
      canonical.rel = 'canonical'
      document.head.appendChild(canonical)
    }
    canonical.href = canonicalUrl

    const structuredData = document.createElement('script')
    structuredData.type = 'application/ld+json'
    structuredData.dataset.blogPosting = 'true'
    structuredData.textContent = JSON.stringify({
      '@context': 'https://schema.org',
      '@type': 'BlogPosting',
      headline: post.title,
      description: post.excerpt,
      image: post.coverImageUrl ? resolveBlogMediaUrl(post.coverImageUrl) : undefined,
      datePublished: post.publishedAt,
      dateModified: post.updatedAt,
      author: { '@type': 'Person', name: post.authorName },
      publisher: { '@type': 'Organization', name: 'VentourKids' },
      mainEntityOfPage: canonicalUrl,
    })
    document.head.appendChild(structuredData)
    return () => structuredData.remove()
  }, [post])

  if (loading) {
    return <PublicShell><p className="text-sm text-neutral-500">Đang tải bài viết...</p></PublicShell>
  }

  if (notFound || !post) {
    return (
      <PublicShell>
        <div className="mx-auto max-w-lg py-20 text-center">
          <Newspaper className="mx-auto text-neutral-300" size={42} />
          <h1 className="mt-4 text-2xl font-medium text-neutral-950">Không tìm thấy bài viết</h1>
          <p className="mt-2 text-sm text-neutral-500">Bài viết không tồn tại hoặc chưa được công bố.</p>
          <Link
            to="/blog"
            className="mt-6 inline-flex rounded-full bg-neutral-950 px-5 py-2.5 text-sm font-medium !text-white hover:bg-neutral-800"
          >
            Xem các bài viết khác
          </Link>
        </div>
      </PublicShell>
    )
  }

  return (
    <PublicShell>
      <article className="mx-auto max-w-3xl">
        <nav aria-label="Breadcrumb" className="mb-6 text-xs text-neutral-400">
          <Link className="hover:!text-neutral-700" to="/blog">Tin tức</Link>
          <span className="mx-2">/</span>
          <span className="text-neutral-600">{BLOG_CATEGORIES[post.category]}</span>
        </nav>
        <header>
          <span className="rounded-full bg-neutral-100 px-3 py-1 text-xs font-semibold text-neutral-600">
            {BLOG_CATEGORIES[post.category] ?? post.category}
          </span>
          <h1 className="mt-4 text-3xl font-medium leading-tight tracking-tight text-neutral-950 sm:text-5xl">
            {post.title}
          </h1>
          <p className="mt-4 text-lg leading-8 text-neutral-600">{post.excerpt}</p>
          <div className="mt-6 flex flex-wrap gap-4 border-y border-black/5 py-4 text-sm text-neutral-500">
            <span className="flex items-center gap-1.5"><UserRound size={15} /> {post.authorName}</span>
            <span className="flex items-center gap-1.5"><CalendarDays size={15} /> {formatBlogDate(post.publishedAt)}</span>
            <span className="flex items-center gap-1.5"><Clock3 size={15} /> {readingMinutes(post.content)} phút đọc</span>
          </div>
        </header>

        {post.coverImageUrl ? (
          <img
            alt={`Ảnh đại diện: ${post.title}`}
            className="mt-8 h-auto max-h-[60vh] w-full rounded-[18px] bg-neutral-100 object-contain sm:max-h-[480px] sm:object-cover"
            decoding="async"
            loading="eager"
            src={resolveBlogMediaUrl(post.coverImageUrl)}
          />
        ) : null}

        <div
          className="blog-content mt-9 space-y-5 overflow-hidden text-[17px] leading-8 text-neutral-700 [&_a]:font-semibold [&_a]:!text-neutral-950 [&_blockquote]:border-l-4 [&_blockquote]:border-neutral-200 [&_blockquote]:pl-4 [&_blockquote]:italic [&_h2]:text-2xl [&_h2]:font-semibold [&_h2]:text-neutral-950 [&_h3]:text-xl [&_h3]:font-semibold [&_h3]:text-neutral-950 [&_img]:h-auto [&_img]:max-h-[60vh] [&_img]:w-full [&_img]:rounded-[18px] [&_img]:bg-neutral-100 [&_img]:object-contain sm:[&_img]:max-h-[480px] sm:[&_img]:object-cover [&_ol]:list-decimal [&_ol]:pl-6 [&_p]:whitespace-pre-wrap [&_ul]:list-disc [&_ul]:pl-6 [&_video]:w-full [&_video]:rounded-[18px]"
          dangerouslySetInnerHTML={{ __html: post.content }}
        />

        <footer className="mt-12 border-t border-black/5 pt-6">
          <Link className="text-sm font-medium !text-neutral-700 hover:!text-neutral-950" to="/blog">
            ← Quay lại danh sách tin tức
          </Link>
        </footer>
      </article>
    </PublicShell>
  )
}

export default PublicBlogDetailPage
