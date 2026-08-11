import { useEffect, useState } from 'react'
import { Plus } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import DataTable from '../../../shared/components/ui/DataTable'
import FilterBar, { FilterSelect } from '../../../shared/components/ui/FilterBar'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { listBlogPosts } from '../api/blogApi'
import { BLOG_CATEGORIES, BLOG_STATUSES, formatBlogDate } from '../blogConfig'

function BlogPostListPage() {
  const navigate = useNavigate()
  const [posts, setPosts] = useState([])
  const [keyword, setKeyword] = useState('')
  const [status, setStatus] = useState('')
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setLoading(true)
      listBlogPosts({ keyword: keyword.trim() || undefined, status: status || undefined })
        .then(setPosts)
        .catch((error) => toast.error(error?.message || 'Không tải được danh sách bài viết.'))
        .finally(() => setLoading(false))
    }, 200)
    return () => window.clearTimeout(timer)
  }, [keyword, status])

  const columns = [
    {
      key: 'title',
      header: 'Bài viết',
      render: (post) => (
        <div>
          <p className="font-medium text-neutral-900">{post.title}</p>
          <p className="mt-0.5 text-xs text-neutral-400">/{post.slug}</p>
        </div>
      ),
    },
    { key: 'category', header: 'Chuyên mục', render: (post) => BLOG_CATEGORIES[post.category] ?? post.category },
    {
      key: 'status',
      header: 'Trạng thái',
      render: (post) => <StatusPill status={post.status} label={BLOG_STATUSES[post.status]} />,
    },
    { key: 'authorName', header: 'Tác giả', render: (post) => post.authorName || '—' },
    { key: 'publishedAt', header: 'Ngày đăng', render: (post) => formatBlogDate(post.publishedAt) },
  ]

  return (
    <>
      <PageHeader
        eyebrow="Nội dung công khai"
        title="Blog VentourKids"
        description="Soạn thảo, xuất bản và lưu trữ tin tức, thông báo và câu chuyện hành trình."
        actions={<Button icon={<Plus size={15} />} onClick={() => navigate('/management/blog-posts/new')}>Viết bài</Button>}
      />
      <FilterBar placeholder="Tìm theo tiêu đề, tóm tắt..." value={keyword} onChange={setKeyword}>
        <FilterSelect
          label="Trạng thái"
          options={Object.entries(BLOG_STATUSES).map(([value, label]) => ({ value, label }))}
          value={status}
          onChange={setStatus}
        />
      </FilterBar>
      {loading ? <p className="text-sm text-neutral-500">Đang tải bài viết...</p> : null}
      {!loading && posts.length > 0 ? (
        <DataTable columns={columns} rows={posts} onRowClick={(post) => navigate(`/management/blog-posts/${post.id}`)} />
      ) : null}
      {!loading && posts.length === 0 ? (
        <p className="text-sm text-neutral-500">Chưa có bài viết nào phù hợp.</p>
      ) : null}
    </>
  )
}

export default BlogPostListPage
