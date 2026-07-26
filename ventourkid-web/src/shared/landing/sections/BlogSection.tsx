import { ArrowRight, CalendarDays, Newspaper } from 'lucide-react'
import { motion } from 'motion/react'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'

import { listPublishedPosts } from '../../../features/blog/api/blogApi'
import {
  BLOG_CATEGORIES,
  formatBlogDate,
  resolveBlogMediaUrl,
} from '../../../features/blog/blogConfig'
import SectionLabel from '../components/SectionLabel'
import { fadeUp } from '../data/landingData'

const PREVIEW_LIMIT = 3

type BlogPreview = {
  id: string
  slug: string
  title: string
  excerpt?: string | null
  category?: string | null
  publishedAt?: string | null
  coverImageUrl?: string | null
}

function BlogSection() {
  const [posts, setPosts] = useState<BlogPreview[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    listPublishedPosts()
      .then((data: BlogPreview[]) => {
        if (!active) return
        const rows = Array.isArray(data) ? data : []
        setPosts(rows.slice(0, PREVIEW_LIMIT))
      })
      .catch(() => {
        if (active) setError('Không tải được tin tức.')
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [])

  return (
    <motion.section
      {...fadeUp}
      className="flex items-center py-16 md:min-h-[70vh] md:py-20 lg:py-24"
      id="blog"
    >
      <div className="mx-auto w-full max-w-[1120px] px-5">
        <SectionLabel>Tin tức</SectionLabel>
        <div className="mx-auto max-w-[900px] text-center">
          <h2 className="text-4xl font-medium leading-tight tracking-normal text-neutral-950 sm:text-5xl md:text-6xl lg:text-[72px] lg:leading-none">
            Cập nhật <span className="text-neutral-500">vận hành</span> & câu chuyện tour
          </h2>
          <p className="mx-auto mt-5 max-w-[640px] text-base leading-7 text-neutral-500 sm:mt-6 sm:text-lg sm:leading-8">
            Thông báo, chính sách an toàn và câu chuyện hành trình mới nhất từ VentourKids.
          </p>
        </div>

        {loading ? <p className="mt-12 text-center text-sm text-neutral-500">Đang tải tin tức...</p> : null}
        {error ? <p className="mt-12 text-center text-sm text-red-500">{error}</p> : null}

        {!loading && !error && posts.length === 0 ? (
          <div className="mt-12 rounded-[18px] border border-dashed border-neutral-300 bg-neutral-50/80 py-14 text-center">
            <Newspaper className="mx-auto text-neutral-300" size={36} />
            <p className="mt-3 text-sm text-neutral-500">Chưa có bài viết công bố. Quay lại sau nhé.</p>
          </div>
        ) : null}

        {!loading && !error && posts.length > 0 ? (
          <div className="mt-10 grid gap-5 sm:mt-12 sm:grid-cols-2 lg:grid-cols-3">
            {posts.map((post) => (
              <motion.article
                className="group overflow-hidden rounded-[16px] bg-white shadow-sm"
                key={post.id}
                whileHover={{ y: -8 }}
              >
                <Link className="block h-full !text-inherit" to={`/blog/${post.slug}`}>
                  {post.coverImageUrl ? (
                    <img
                      alt={post.title}
                      className="h-[200px] w-full object-cover transition duration-500 group-hover:scale-[1.03]"
                      loading="lazy"
                      src={resolveBlogMediaUrl(post.coverImageUrl)}
                    />
                  ) : (
                    <div className="grid h-[200px] place-items-center bg-gradient-to-br from-neutral-100 to-neutral-200">
                      <Newspaper className="text-neutral-400" size={32} aria-hidden />
                    </div>
                  )}
                  <div className="p-5">
                    <span className="rounded-full bg-neutral-100 px-2.5 py-1 text-[11px] font-semibold text-neutral-600">
                      {BLOG_CATEGORIES[post.category as keyof typeof BLOG_CATEGORIES] ?? post.category ?? 'Tin tức'}
                    </span>
                    <h3 className="mt-3 line-clamp-2 text-lg font-semibold leading-snug text-neutral-950">
                      {post.title}
                    </h3>
                    <p className="mt-2 line-clamp-3 text-sm leading-6 text-neutral-500">
                      {post.excerpt || 'Đọc bài viết để xem chi tiết.'}
                    </p>
                    <div className="mt-4 flex items-center justify-between gap-3 text-xs text-neutral-400">
                      <span className="inline-flex items-center gap-1">
                        <CalendarDays size={13} />
                        {formatBlogDate(post.publishedAt)}
                      </span>
                      <span className="inline-flex items-center gap-1 font-medium text-neutral-700 group-hover:text-neutral-950">
                        Đọc tiếp <ArrowRight size={14} />
                      </span>
                    </div>
                  </div>
                </Link>
              </motion.article>
            ))}
          </div>
        ) : null}

        <div className="mt-10 flex justify-center">
          <motion.div whileHover={{ scale: 1.04 }} whileTap={{ scale: 0.98 }}>
            <Link
              className="inline-flex items-center gap-3 rounded-full bg-neutral-950 px-6 py-3 text-sm font-medium !text-white hover:bg-neutral-800"
              to="/blog"
            >
              Xem tất cả tin tức <ArrowRight size={16} className="!text-white" />
            </Link>
          </motion.div>
        </div>
      </div>
    </motion.section>
  )
}

export default BlogSection
