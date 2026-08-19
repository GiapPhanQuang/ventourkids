import { Editor } from '@tinymce/tinymce-react'
import { useMemo } from 'react'

import 'tinymce/tinymce'
import 'tinymce/icons/default'
import 'tinymce/models/dom'
import 'tinymce/themes/silver'
import 'tinymce/plugins/advlist'
import 'tinymce/plugins/autolink'
import 'tinymce/plugins/autoresize'
import 'tinymce/plugins/code'
import 'tinymce/plugins/image'
import 'tinymce/plugins/link'
import 'tinymce/plugins/lists'
import 'tinymce/plugins/media'
import 'tinymce/plugins/table'
import 'tinymce/skins/content/default/content.min.css'
import 'tinymce/skins/ui/oxide/skin.min.css'

import { uploadBlogMedia } from '../api/blogApi'

function BlogRichTextEditor({ value, onChange, disabled = false }) {
  const init = useMemo(
    () => ({
      height: 680,
      min_height: 680,
      menubar: false,
      branding: false,
      promotion: false,
      statusbar: true,
      // Hide TinyMCE "Element Path" (p / div / …) — UI chrome, not article content.
      elementpath: false,
      resize: true,
      skin: false,
      content_css: false,
      plugins: 'lists link image media table code autoresize autolink advlist',
      toolbar:
        'undo redo | blocks fontfamily fontsize | bold italic underline | bullist numlist | link image media table | removeformat code',
      block_formats: 'Paragraph=p; Heading 2=h2; Heading 3=h3; Quote=blockquote',
      font_family_formats: 'Inter=Inter, system-ui, sans-serif; Arial=arial,helvetica,sans-serif; Times New Roman=times new roman,times,serif; Courier New=courier new,courier,monospace',
      font_size_formats: '12px 14px 16px 18px 20px 24px 28px 32px 36px',
      automatic_uploads: true,
      paste_data_images: false,
      convert_urls: false,
      relative_urls: false,
      media_live_embeds: true,
      file_picker_types: 'image media',
      // Show Title + Alternative description when inserting/editing images.
      image_title: true,
      image_description: true,
      image_dimensions: true,
      content_style:
        'body { font-family: Inter, system-ui, sans-serif; font-size: 16px; line-height: 1.75; color: #404040; min-height: 560px; } img, video { max-width: 100%; height: auto; border-radius: 12px; }',
      images_upload_handler: async (blobInfo, progress) => {
        progress(10)
        const file = blobInfo.blob()
        const uploaded = await uploadBlogMedia(file, 'CONTENT')
        progress(100)
        return uploaded.url
      },
      file_picker_callback: (callback, _value, meta) => {
        const input = document.createElement('input')
        input.type = 'file'
        input.accept = meta.filetype === 'image' ? 'image/*' : 'video/mp4,video/webm'
        input.onchange = async () => {
          const file = input.files?.[0]
          if (!file) return
          const uploaded = await uploadBlogMedia(file, 'CONTENT')
          const baseName = file.name.replace(/\.[^.]+$/, '')
          callback(uploaded.url, {
            title: baseName,
            alt: baseName,
          })
        }
        input.click()
      },
    }),
    [],
  )

  return (
    <div className={disabled ? 'pointer-events-none opacity-60' : undefined}>
      <Editor
        disabled={disabled}
        init={init}
        licenseKey="gpl"
        value={value}
        onEditorChange={onChange}
      />
    </div>
  )
}

export default BlogRichTextEditor
