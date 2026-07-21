import { useEffect, useState } from 'react'
import { ArrowRight, CalendarDays, Clock3, Newspaper } from 'lucide-react'
import { Link } from 'react-router-dom'

import PublicShell from '../../tourpackage/components/PublicShell'
import { listPublishedPosts } from '../api/blogApi'
import { BLOG_CATEGORIES, formatBlogDate, readingMinutes, resolveBlogMediaUrl } from '../blogConfig'

const inputClasses =
  'rounded-xl border border-neutral-200 bg-white px-4 py-2.5 text-sm outline-none focus:border-neutral-400'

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
      <header className="mb-8 max-w-3xl">
        <p className="text-xs font-semibold uppercase tracking-[0.18em] text-emerald-700">Góc VentourKids</p>
        <h1 className="mt-2 text-3xl font-bold tracking-tight text-neutral-950 sm:text-4xl">
          Tin tức, thông báo và câu chuyện hành trình
        </h1>
        <p className="mt-3 text-sm leading-6 text-neutral-600">
          Theo dõi thông tin vận hành, chính sách an toàn và những kinh nghiệm hữu ích cho chuyến đi của nhà trường.
        </p>
      </header>

      <section aria-label="Bộ lọc bài viết" className="mb-8 grid gap-3 rounded-2xl bg-neutral-50 p-4 sm:grid-cols-[1fr_240px]">
        <label className="grid gap-1.5 text-xs font-medium text-neutral-600">
          Tìm kiếm
          <input
            className={inputClasses}
            placeholder="Tìm theo tiêu đề hoặc nội dung tóm tắt..."
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
          />
        </label>
        <label className="grid gap-1.5 text-xs font-medium text-neutral-600">
          Chuyên mục
          <select className={inputClasses} value={category} onChange={(event) => setCategory(event.target.value)}>
            <option value="">Tất cả chuyên mục</option>
            {Object.entries(BLOG_CATEGORIES).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
        </label>
      </section>

      {loading ? <p className="text-sm text-neutral-500">Đang tải bài viết...</p> : null}
      {error ? <p role="alert" className="text-sm text-red-600">{error}</p> : null}

      {!loading && !error && posts.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-neutral-300 py-16 text-center">
          <Newspaper className="mx-auto text-neutral-300" size={36} />
          <h2 className="mt-3 font-semibold text-neutral-800">Chưa có bài viết phù hợp</h2>
          <p className="mt-1 text-sm text-neutral-500">Hãy thử từ khóa hoặc chuyên mục khác.</p>
        </div>
      ) : null}

      {!loading && !error && posts.length > 0 ? (
        <section aria-label="Danh sách bài viết" className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
          {posts.map((post) => (
            <article key={post.id} className="group overflow-hidden rounded-2xl border border-neutral-200 bg-white">
              <Link to={`/blog/${post.slug}`} className="block h-full">
                {post.coverImageUrl ? (
                  <img
                    alt={`Ảnh đại diện: ${post.title}`}
                    className="h-48 w-full object-cover transition duration-300 group-hover:scale-[1.02]"
                    loading="lazy"
                    src={resolveBlogMediaUrl(post.coverImageUrl)}
                  />
                ) : (
                  <div className="grid h-48 place-items-center bg-gradient-to-br from-emerald-50 to-sky-50">
                    <Newspaper className="text-emerald-700/40" size={38} aria-hidden />
                  </div>
                )}
                <div className="p-5">
                  <span className="rounded-full bg-emerald-50 px-2.5 py-1 text-[11px] font-semibold text-emerald-800">
                    {BLOG_CATEGORIES[post.category] ?? post.category}
                  </span>
                  <h2 className="mt-3 line-clamp-2 text-lg font-bold leading-snug text-neutral-900 group-hover:text-emerald-800">
                    {post.title}
                  </h2>
                  <p className="mt-2 line-clamp-3 text-sm leading-6 text-neutral-600">{post.excerpt}</p>
                  <div className="mt-4 flex flex-wrap items-center gap-3 text-xs text-neutral-400">
                    <span className="flex items-center gap-1"><CalendarDays size={13} /> {formatBlogDate(post.publishedAt)}</span>
                    <span className="flex items-center gap-1"><Clock3 size={13} /> {readingMinutes(post.content)} phút đọc</span>
                  </div>
                  <span className="mt-4 inline-flex items-center gap-1 text-sm font-semibold text-emerald-800">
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
