import { useEffect, useState } from 'react'
import { CalendarDays, Clock3, Newspaper, UserRound } from 'lucide-react'
import { Link, useParams } from 'react-router-dom'

import PublicShell from '../../tourpackage/components/PublicShell'
import { getPublishedPost } from '../api/blogApi'
import {
  BLOG_CATEGORIES,
  formatBlogDate,
  readingMinutes,
  resolveBlogContentMediaUrls,
  resolveBlogMediaUrl,
} from '../blogConfig'

const BLOG_FALLBACK_HERO =
  'https://images.unsplash.com/photo-1512428559087-560fa5ceab42?auto=format&fit=crop&w=2000&q=80'

function upsertMeta(selector, attributes, content) {
  let element = document.head.querySelector(selector)
  if (!element) {
    element = document.createElement('meta')
    Object.entries(attributes).forEach(([key, value]) => element.setAttribute(key, value))
    document.head.appendChild(element)
  }
  element.setAttribute('content', content)
}

function BlogHeroMeta({ post }) {
  const category = BLOG_CATEGORIES[post.category] ?? post.category
  return (
    <header className="max-w-3xl">
      <span className="inline-flex rounded-full border border-white/25 bg-white/18 px-3 py-1 text-xs font-semibold text-white backdrop-blur-md">
        {category}
      </span>
      <h1 className="mt-3 text-3xl font-medium leading-tight tracking-tight sm:text-5xl">{post.title}</h1>
      {post.excerpt ? (
        <p className="mt-4 max-w-2xl text-base leading-7 text-white/85 sm:text-lg">{post.excerpt}</p>
      ) : null}
      <div className="mt-6 flex flex-wrap gap-4 text-sm text-white/75">
        <span className="flex items-center gap-1.5">
          <UserRound size={15} /> {post.authorName}
        </span>
        <span className="flex items-center gap-1.5">
          <CalendarDays size={15} /> {formatBlogDate(post.publishedAt)}
        </span>
        <span className="flex items-center gap-1.5">
          <Clock3 size={15} /> {readingMinutes(post.content)} phút đọc
        </span>
      </div>
    </header>
  )
}

function PublicBlogDetailPage() {
  const { slug } = useParams()
  const [post, setPost] = useState(null)
  const [loading, setLoading] = useState(true)
  const [notFound, setNotFound] = useState(false)

  useEffect(() => {
    setLoading(true)
    setNotFound(false)
    getPublishedPost(slug)
      .then((data) => {
        setPost(data)
        setNotFound(false)
      })
      .catch(() => {
        setPost(null)
        setNotFound(true)
      })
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
    return (
      <PublicShell
        activeHref="/blog"
        heroImage={BLOG_FALLBACK_HERO}
        heroAlt=""
        hero={
          <header className="max-w-xl">
            <p className="text-xs font-semibold uppercase tracking-[0.18em] text-white/80">Tin tức</p>
            <h1 className="mt-2 text-3xl font-medium tracking-tight sm:text-4xl">Đang tải bài viết…</h1>
          </header>
        }
      >
        <p className="text-sm text-neutral-500">Đang tải nội dung bài viết…</p>
      </PublicShell>
    )
  }

  if (notFound || !post) {
    return (
      <PublicShell
        activeHref="/blog"
        heroImage={BLOG_FALLBACK_HERO}
        heroAlt=""
        hero={
          <header className="max-w-xl">
            <nav aria-label="Breadcrumb" className="text-xs text-white/70">
              <Link className="hover:text-white" to="/blog">
                Tin tức
              </Link>
            </nav>
            <h1 className="mt-3 text-3xl font-medium tracking-tight sm:text-5xl">Không tìm thấy bài viết</h1>
            <p className="mt-3 text-sm leading-6 text-white/80 sm:text-base">
              Bài viết không tồn tại hoặc chưa được công bố.
            </p>
          </header>
        }
      >
        <div className="mx-auto max-w-lg py-6 text-center">
          <Newspaper className="mx-auto text-neutral-300" size={42} />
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
    <PublicShell
      activeHref="/blog"
      heroImage={post.coverImageUrl ? resolveBlogMediaUrl(post.coverImageUrl) : BLOG_FALLBACK_HERO}
      heroAlt={`Ảnh đại diện: ${post.title}`}
      hero={<BlogHeroMeta post={post} />}
    >
      <article className="mx-auto max-w-3xl">
        <div
          className="blog-content space-y-5 overflow-hidden text-[17px] leading-8 text-neutral-700 [&_a]:font-semibold [&_a]:!text-neutral-950 [&_blockquote]:border-l-4 [&_blockquote]:border-neutral-200 [&_blockquote]:pl-4 [&_blockquote]:italic [&_h2]:text-2xl [&_h2]:font-semibold [&_h2]:text-neutral-950 [&_h3]:text-xl [&_h3]:font-semibold [&_h3]:text-neutral-950 [&_img]:h-auto [&_img]:w-full [&_img]:max-h-[70vh] [&_img]:rounded-[18px] [&_img]:bg-neutral-100 [&_img]:object-contain [&_ol]:list-decimal [&_ol]:pl-6 [&_p]:whitespace-pre-wrap [&_ul]:list-disc [&_ul]:pl-6 [&_video]:w-full [&_video]:rounded-[18px]"
          dangerouslySetInnerHTML={{ __html: resolveBlogContentMediaUrls(post.content) }}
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
