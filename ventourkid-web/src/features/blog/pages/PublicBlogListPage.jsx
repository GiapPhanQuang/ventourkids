import { useEffect, useState } from 'react'
import { ArrowRight, CalendarDays, Clock3, Newspaper } from 'lucide-react'
import { Link } from 'react-router-dom'

import PublicShell from '../../tourpackage/components/PublicShell'
import { listPublishedPosts } from '../api/blogApi'
import { BLOG_CATEGORIES, formatBlogDate, readingMinutes, resolveBlogMediaUrl } from '../blogConfig'

const inputClasses =
  'rounded-full border border-neutral-200 bg-white px-4 py-2.5 text-sm outline-none transition focus:border-neutral-400'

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
    <PublicShell>
      <header className="mb-7 max-w-2xl">
        <p className="text-xs font-medium uppercase tracking-[0.16em] text-neutral-500">Tin tức</p>
        <h1 className="mt-2 text-3xl font-medium tracking-tight text-neutral-950 sm:text-4xl">
          Tin tức và thông báo
        </h1>
        <p className="mt-2 text-sm leading-6 text-neutral-500">
          Theo dõi vận hành, chính sách an toàn và câu chuyện hành trình từ VentourKids.
        </p>
      </header>

      <section
        aria-label="Bộ lọc bài viết"
        className="mb-8 grid gap-3 rounded-[18px] border border-black/5 bg-white p-4 sm:grid-cols-[1fr_220px] sm:p-5"
      >
        <label className="grid gap-1.5 text-xs font-medium text-neutral-500">
          Tìm kiếm
          <input
            className={inputClasses}
            placeholder="Tìm theo tiêu đề hoặc tóm tắt..."
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
          />
        </label>
        <label className="grid gap-1.5 text-xs font-medium text-neutral-500">
          Chuyên mục
          <select className={inputClasses} value={category} onChange={(event) => setCategory(event.target.value)}>
            <option value="">Tất cả</option>
            {Object.entries(BLOG_CATEGORIES).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
        </label>
      </section>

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
        <section aria-label="Danh sách bài viết" className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {posts.map((post) => (
            <article
              key={post.id}
              className="group overflow-hidden rounded-[16px] bg-white transition hover:-translate-y-1 hover:shadow-[0_18px_40px_rgba(0,0,0,0.08)]"
            >
              <Link to={`/blog/${post.slug}`} className="block h-full !text-inherit">
                {post.coverImageUrl ? (
                  <img
                    alt={`Ảnh đại diện: ${post.title}`}
                    className="h-[190px] w-full bg-neutral-100 object-cover transition duration-500 group-hover:scale-[1.03] sm:h-[220px]"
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
                  <span className="rounded-full bg-neutral-100 px-2.5 py-1 text-[11px] font-semibold text-neutral-600">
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
    </PublicShell>
  )
}

export default PublicBlogListPage
