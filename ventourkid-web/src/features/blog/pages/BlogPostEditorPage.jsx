import { useEffect, useRef, useState } from 'react'
import { ExternalLink, ImageUp, LoaderCircle } from 'lucide-react'
import { Controller, useForm, useWatch } from 'react-hook-form'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import BlogRichTextEditor from '../components/BlogRichTextEditor'
import {
  archiveBlogPost,
  createBlogPost,
  getBlogPost,
  publishBlogPost,
  updateBlogPost,
  uploadBlogMedia,
} from '../api/blogApi'
import { BLOG_CATEGORIES, BLOG_STATUSES, resolveBlogMediaUrl } from '../blogConfig'

const EMPTY_FORM = {
  title: '',
  excerpt: '',
  content: '',
  coverImageUrl: '',
  category: 'NEWS',
  mediaJson: '[]',
}

const inputClasses =
  'w-full rounded-xl border border-neutral-200 bg-white px-4 py-2.5 text-sm outline-none focus:border-neutral-400 disabled:bg-neutral-50 disabled:text-neutral-500'

function stringifyMedia(media) {
  return JSON.stringify(Array.isArray(media) ? media : [], null, 2)
}

function parseMediaJson(value) {
  const trimmed = value?.trim()
  if (!trimmed) return []
  const parsed = JSON.parse(trimmed)
  if (!Array.isArray(parsed)) {
    throw new Error('Media phải là một mảng JSON.')
  }
  return parsed
}

function Field({ label, error, hint, children }) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-xs font-medium text-neutral-600">{label}</span>
      {children}
      {hint ? <span className="mt-1 block text-xs text-neutral-400">{hint}</span> : null}
      {error ? <span className="mt-1 block text-xs text-red-600">{error.message}</span> : null}
    </label>
  )
}

function BlogPostEditorPage() {
  const { id } = useParams()
  const isNew = id === undefined || id === 'new'
  const navigate = useNavigate()
  const coverInputRef = useRef(null)
  const [post, setPost] = useState(null)
  const [loading, setLoading] = useState(!isNew)
  const [saving, setSaving] = useState(false)
  const [uploadingCover, setUploadingCover] = useState(false)
  const [confirmAction, setConfirmAction] = useState(null)

  const {
    register,
    handleSubmit,
    reset,
    control,
    setValue,
    formState: { errors },
  } = useForm({ defaultValues: EMPTY_FORM })

  useEffect(() => {
    if (isNew) return
    getBlogPost(id)
      .then((data) => {
        setPost(data)
        reset({
          title: data.title ?? '',
          excerpt: data.excerpt ?? '',
          content: data.content ?? '',
          coverImageUrl: data.coverImageUrl ?? '',
          category: data.category ?? 'NEWS',
          mediaJson: stringifyMedia(data.media),
        })
      })
      .catch((error) => {
        toast.error(error?.message || 'Không tải được bài viết.')
        navigate('/management/blog-posts')
      })
      .finally(() => setLoading(false))
  }, [id, isNew, navigate, reset])

  const readOnly = post?.status === 'ARCHIVED'
  const coverImageUrl = useWatch({ control, name: 'coverImageUrl' })

  const onSubmit = async (values) => {
    let media
    try {
      media = parseMediaJson(values.mediaJson)
    } catch (error) {
      toast.error(error?.message || 'Media không đúng định dạng JSON.')
      return
    }
    setSaving(true)
    const payload = {
      title: values.title.trim(),
      excerpt: values.excerpt.trim(),
      content: values.content.trim(),
      coverImageUrl: values.coverImageUrl.trim(),
      category: values.category,
      media,
    }
    try {
      if (isNew) {
        const created = await createBlogPost(payload)
        toast.success('Đã tạo bản nháp.')
        navigate(`/management/blog-posts/${created.id}`)
      } else {
        const updated = await updateBlogPost(id, payload)
        setPost(updated)
        toast.success('Đã lưu bài viết.')
      }
    } catch (error) {
      toast.error(error?.message || 'Không thể lưu bài viết.')
    } finally {
      setSaving(false)
    }
  }

  const onCoverSelected = async (event) => {
    const file = event.target.files?.[0]
    if (!file) return
    setUploadingCover(true)
    try {
      const uploaded = await uploadBlogMedia(file, 'COVER')
      setValue('coverImageUrl', uploaded.url, { shouldDirty: true, shouldValidate: true })
      toast.success('Đã tải ảnh đại diện lên S3.')
    } catch (error) {
      toast.error(error?.message || 'Không thể tải ảnh đại diện.')
    } finally {
      setUploadingCover(false)
      event.target.value = ''
    }
  }

  const onConfirmAction = async () => {
    const action = confirmAction
    setConfirmAction(null)
    try {
      const updated = action === 'publish' ? await publishBlogPost(id) : await archiveBlogPost(id)
      setPost(updated)
      toast.success(action === 'publish' ? 'Bài viết đã được xuất bản.' : 'Bài viết đã được lưu trữ.')
    } catch (error) {
      toast.error(error?.message || 'Không thể thay đổi trạng thái bài viết.')
    }
  }

  if (loading) return <p className="text-sm text-neutral-500">Đang tải bài viết...</p>

  return (
    <>
      <PageHeader
        eyebrow="Nội dung công khai"
        title={isNew ? 'Viết bài mới' : post?.title || 'Chỉnh sửa bài viết'}
        description={isNew ? 'Bài viết mới luôn được lưu ở trạng thái bản nháp.' : undefined}
        actions={
          !isNew && post ? (
            <div className="flex flex-wrap items-center gap-2">
              <StatusPill status={post.status} label={BLOG_STATUSES[post.status]} />
              {post.status === 'PUBLISHED' ? (
                <Link
                  className="inline-flex items-center gap-1 text-sm font-medium text-emerald-800 hover:underline"
                  target="_blank"
                  to={`/blog/${post.slug}`}
                >
                  Xem bài công khai <ExternalLink size={14} />
                </Link>
              ) : null}
              {post.status !== 'PUBLISHED' && post.status !== 'ARCHIVED' ? (
                <Button size="sm" onClick={() => setConfirmAction('publish')}>Xuất bản</Button>
              ) : null}
              {post.status !== 'ARCHIVED' ? (
                <Button size="sm" variant="outline" onClick={() => setConfirmAction('archive')}>Lưu trữ</Button>
              ) : null}
            </div>
          ) : undefined
        }
      />

      <form className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_320px]" onSubmit={handleSubmit(onSubmit)}>
        <Card className="space-y-5">
          <Field label="Tiêu đề" error={errors.title}>
            <input
              className={inputClasses}
              disabled={readOnly}
              {...register('title', {
                required: 'Vui lòng nhập tiêu đề.',
                maxLength: { value: 200, message: 'Tiêu đề tối đa 200 ký tự.' },
              })}
            />
          </Field>
          <Field label="Mô tả ngắn" error={errors.excerpt} hint="Dùng trên trang danh sách và thẻ mô tả SEO.">
            <textarea
              className={inputClasses}
              disabled={readOnly}
              rows={3}
              {...register('excerpt', {
                required: 'Vui lòng nhập mô tả ngắn.',
                maxLength: { value: 500, message: 'Mô tả tối đa 500 ký tự.' },
              })}
            />
          </Field>
          <Field
            label="Nội dung"
            error={errors.content}
            hint="Soạn thảo bằng TinyMCE. Ảnh/video trong nội dung được upload lên S3 và sanitize trước khi lưu."
          >
            <Controller
              control={control}
              name="content"
              rules={{
                required: 'Vui lòng nhập nội dung.',
                maxLength: { value: 100000, message: 'Nội dung tối đa 100.000 ký tự.' },
              }}
              render={({ field }) => (
                <BlogRichTextEditor disabled={readOnly} value={field.value} onChange={field.onChange} />
              )}
            />
          </Field>
        </Card>

        <div className="space-y-5">
          <Card className="space-y-4">
            <Field label="Chuyên mục" error={errors.category}>
              <select className={inputClasses} disabled={readOnly} {...register('category', { required: true })}>
                {Object.entries(BLOG_CATEGORIES).map(([value, label]) => (
                  <option key={value} value={value}>{label}</option>
                ))}
              </select>
            </Field>
            <Field
              label="Ảnh đại diện"
              error={errors.coverImageUrl}
              hint="JPEG/PNG/WebP/GIF, tối đa 10 MB. File được lưu trên S3."
            >
              <input type="hidden" {...register('coverImageUrl')} />
              <div className="flex flex-wrap gap-2">
                <Button
                  disabled={readOnly || uploadingCover}
                  size="sm"
                  type="button"
                  variant="outline"
                  onClick={() => coverInputRef.current?.click()}
                >
                  {uploadingCover ? (
                    <>
                      <LoaderCircle className="mr-1 animate-spin" size={14} />
                      Đang tải...
                    </>
                  ) : (
                    <>
                      <ImageUp className="mr-1" size={14} />
                      Tải ảnh lên S3
                    </>
                  )}
                </Button>
                {coverImageUrl ? (
                  <Button
                    disabled={readOnly}
                    size="sm"
                    type="button"
                    variant="ghost"
                    onClick={() => setValue('coverImageUrl', '', { shouldDirty: true })}
                  >
                    Gỡ ảnh
                  </Button>
                ) : null}
              </div>
              <input
                ref={coverInputRef}
                accept="image/jpeg,image/png,image/webp,image/gif"
                className="hidden"
                disabled={readOnly}
                type="file"
                onChange={onCoverSelected}
              />
            </Field>
            {coverImageUrl ? (
              <img
                alt="Xem trước ảnh đại diện"
                className="h-40 w-full rounded-xl object-cover"
                src={resolveBlogMediaUrl(coverImageUrl)}
              />
            ) : null}
          </Card>
          <Card>
            <Field
              label="Media đính kèm"
              error={errors.mediaJson}
              hint="JSON array ảnh/video; mỗi item có thể có url, mediaType, caption, students, faceMatches."
            >
              <textarea
                className={`${inputClasses} font-mono`}
                disabled={readOnly}
                rows={9}
                spellCheck={false}
                {...register('mediaJson', {
                  validate: (value) => {
                    try {
                      parseMediaJson(value)
                      return true
                    } catch (error) {
                      return error?.message || 'Media không đúng định dạng JSON.'
                    }
                  },
                })}
              />
            </Field>
          </Card>
          <div className="flex flex-wrap gap-2">
            {!readOnly ? <Button disabled={saving} type="submit">{isNew ? 'Lưu bản nháp' : 'Lưu thay đổi'}</Button> : null}
            <Button type="button" variant="ghost" onClick={() => navigate('/management/blog-posts')}>Quay lại</Button>
          </div>
          {readOnly ? <p className="text-xs text-neutral-500">Bài đã lưu trữ chỉ được đọc để bảo toàn lịch sử nội dung.</p> : null}
        </div>
      </form>

      <ConfirmDialog
        open={confirmAction !== null}
        title={confirmAction === 'publish' ? 'Xuất bản bài viết?' : 'Lưu trữ bài viết?'}
        description={
          confirmAction === 'publish'
            ? 'Bài viết sẽ hiển thị công khai ngay trên trang tin tức VentourKids.'
            : 'Bài viết sẽ bị ẩn khỏi trang công khai và không thể chỉnh sửa.'
        }
        confirmText={confirmAction === 'publish' ? 'Xuất bản' : 'Lưu trữ'}
        cancelText="Huỷ"
        onClose={() => setConfirmAction(null)}
        onConfirm={onConfirmAction}
      />
    </>
  )
}

export default BlogPostEditorPage
