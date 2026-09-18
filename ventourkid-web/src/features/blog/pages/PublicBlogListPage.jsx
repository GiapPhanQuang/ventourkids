import { useEffect, useState } from 'react'
import { ArrowRight, CalendarDays, Clock3, Newspaper } from 'lucide-react'
import { Link } from 'react-router-dom'

import BrandLogo from '../../../shared/landing/components/BrandLogo'
import MarketingHeroHeader from '../../../shared/landing/components/MarketingHeroHeader'
import { listPublishedPosts } from '../api/blogApi'
import { BLOG_CATEGORIES, formatBlogDate, readingMinutes, resolveBlogMediaUrl } from '../blogConfig'

const inputClasses =
  'rounded-full border border-white/30 bg-white/18 px-4 py-2.5 text-sm text-white outline-none backdrop-blur-md transition placeholder:text-white/70 focus:border-white/60'

function PublicBlogListPage() {
  const [posts, setPosts] = useState([])
  const [keyword, setKeyword] = useState('')
  const [category, setCategory] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    document.title = 'Tin tức & thông báo | VentourKids'
    const description = 'Tin tức, thông báo vận hành, cập nhật chính sách và câu chuyện tour từ VentourKids.'
    let meta = document.querySelector('meta[name="description"]')
    if (!meta) {
      meta = document.createElement('meta')
      meta.name = 'description'
      document.head.appendChild(meta)
    }
    meta.content = description
  }, [])

  useEffect(() => {
    document.documentElement.classList.add('landing-page-html')
    document.body.classList.add('landing-page-body')
    return () => {
      document.documentElement.classList.remove('landing-page-html')
      document.body.classList.remove('landing-page-body')
    }
  }, [])

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setLoading(true)
      setError('')
      listPublishedPosts({ keyword: keyword.trim() || undefined, category: category || undefined })
        .then(setPosts)
        .catch(() => setError('Không tải được bài viết. Vui lòng thử lại sau.'))
        .finally(() => setLoading(false))
    }, 250)
    return () => window.clearTimeout(timer)
  }, [keyword, category])

  return (
    <main className="min-h-screen overflow-x-clip bg-[#efefef] font-sans text-neutral-950">
      <section className="relative isolate min-h-[68vh] overflow-hidden rounded-b-[18px] bg-neutral-950 text-white sm:min-h-[74vh] sm:rounded-b-[24px]">
        <div className="absolute inset-0 bg-[url('https://images.unsplash.com/photo-1512428559087-560fa5ceab42?auto=format&fit=crop&w=2000&q=80')] bg-cover bg-center" />
        <div className="absolute inset-0 bg-gradient-to-b from-black/35 via-black/25 to-black/55" />
        <div className="absolute inset-0 bg-[radial-gradient(circle_at_20%_12%,rgba(255,255,255,0.22),transparent_34%),radial-gradient(circle_at_80%_0%,rgba(255,137,75,0.26),transparent_40%),linear-gradient(100deg,rgba(0,0,0,0.16),transparent_42%,rgba(0,0,0,0.1))]" />

        <MarketingHeroHeader activeHref="/blog" />

        <div className="relative z-10 mx-auto max-w-[1120px] px-5 pb-14 pt-16 sm:pb-16 sm:pt-20 md:pb-20">
          <header className="max-w-2xl">
            <p className="text-xs font-semibold uppercase tracking-[0.18em] text-white/80">Tin tức</p>
            <h1 className="mt-2 text-3xl font-medium tracking-tight sm:text-5xl">Tin tức và thông báo</h1>
            <p className="mt-3 text-sm leading-6 text-white/85 sm:text-base">
              Theo dõi vận hành, chính sách an toàn và câu chuyện hành trình từ VentourKids.
            </p>
          </header>

          <section
            aria-label="Bộ lọc bài viết"
            className="mt-6 grid max-w-[760px] gap-3 rounded-[20px] border border-white/25 bg-white/10 p-4 backdrop-blur-md sm:grid-cols-[1fr_220px] sm:p-5"
          >
            <label className="grid gap-1.5 text-xs font-semibold text-white/90">
              Tìm kiếm
              <input
                className={inputClasses}
                placeholder="Tìm theo tiêu đề hoặc tóm tắt..."
                value={keyword}
                onChange={(event) => setKeyword(event.target.value)}
              />
            </label>
            <label className="grid gap-1.5 text-xs font-semibold text-white/90">
              Chuyên mục
              <select className={inputClasses} value={category} onChange={(event) => setCategory(event.target.value)}>
                <option className="text-neutral-900" value="">Tất cả</option>
                {Object.entries(BLOG_CATEGORIES).map(([value, label]) => (
                  <option className="text-neutral-900" key={value} value={value}>{label}</option>
                ))}
              </select>
            </label>
          </section>
        </div>
      </section>

      <section className="bg-white">
        <div className="mx-auto max-w-[1120px] px-5 py-10 md:py-14">
          {loading ? <p className="text-sm text-neutral-500">Đang tải bài viết...</p> : null}
          {error ? <p role="alert" className="text-sm text-red-600">{error}</p> : null}

          {!loading && !error && posts.length === 0 ? (
            <div className="rounded-[16px] border border-dashed border-neutral-300 bg-white/60 py-16 text-center">
              <Newspaper className="mx-auto text-neutral-300" size={36} />
              <h2 className="mt-3 font-semibold text-neutral-800">Chưa có bài viết phù hợp</h2>
              <p className="mt-1 text-sm text-neutral-500">Hãy thử từ khóa hoặc chuyên mục khác.</p>
            </div>
          ) : null}

          {!loading && !error && posts.length > 0 ? (
            <section aria-label="Danh sách bài viết" className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
              {posts.map((post) => (
                <article
                  key={post.id}
                  className="group overflow-hidden rounded-[22px] border border-white/80 bg-white/95 shadow-[0_12px_34px_rgba(15,28,44,0.08)] transition hover:-translate-y-1 hover:shadow-[0_24px_54px_rgba(15,28,44,0.16)]"
                >
                  <Link to={`/blog/${post.slug}`} className="block h-full !text-inherit">
                    {post.coverImageUrl ? (
                      <img
                        alt={`Ảnh đại diện: ${post.title}`}
                        className="h-[200px] w-full bg-neutral-100 object-cover transition duration-500 group-hover:scale-[1.03] sm:h-[228px]"
                        decoding="async"
                        loading="lazy"
                        src={resolveBlogMediaUrl(post.coverImageUrl)}
                      />
                    ) : (
                      <div className="grid h-[200px] place-items-center bg-gradient-to-br from-neutral-100 to-neutral-200 sm:h-[220px]">
                        <Newspaper className="text-neutral-400" size={36} aria-hidden />
                      </div>
                    )}
                    <div className="p-5">
                      <span className="rounded-full bg-[#EEF5FF] px-2.5 py-1 text-[11px] font-semibold text-[#1D4E89]">
                        {BLOG_CATEGORIES[post.category] ?? post.category}
                      </span>
                      <h2 className="mt-3 line-clamp-2 text-lg font-semibold leading-snug text-neutral-950">
                        {post.title}
                      </h2>
                      <p className="mt-2 line-clamp-3 text-sm leading-6 text-neutral-500">{post.excerpt}</p>
                      <div className="mt-4 flex flex-wrap items-center gap-3 text-xs text-neutral-400">
                        <span className="flex items-center gap-1"><CalendarDays size={13} /> {formatBlogDate(post.publishedAt)}</span>
                        <span className="flex items-center gap-1"><Clock3 size={13} /> {readingMinutes(post.content)} phút đọc</span>
                      </div>
                      <span className="mt-4 inline-flex items-center gap-1 text-sm font-medium text-neutral-700 group-hover:text-neutral-950">
                        Đọc bài viết <ArrowRight size={15} />
                      </span>
                    </div>
                  </Link>
                </article>
              ))}
            </section>
          ) : null}
        </div>
      </section>

      <footer className="border-t border-neutral-200/80 bg-white">
        <div className="mx-auto flex max-w-[1120px] flex-col items-start justify-between gap-4 px-5 py-8 text-sm text-neutral-500 sm:flex-row sm:items-center">
          <BrandLogo />
          <p>© 2026 VentourKids</p>
          <div className="flex gap-5">
            <Link className="hover:text-neutral-900" to="/home">
              Trang chủ
            </Link>
            <Link className="hover:text-neutral-900" to="/contact">
              Liên hệ
            </Link>
          </div>
        </div>
      </footer>
    </main>
  )
}

export default PublicBlogListPage
