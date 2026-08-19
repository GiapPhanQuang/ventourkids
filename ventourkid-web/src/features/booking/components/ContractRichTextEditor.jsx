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
import 'tinymce/plugins/link'
import 'tinymce/plugins/lists'
import 'tinymce/plugins/table'
import 'tinymce/skins/content/default/content.min.css'
import 'tinymce/skins/ui/oxide/skin.min.css'

export default function ContractRichTextEditor({ value, onChange, readOnly = false, height = 680 }) {
  const init = useMemo(() => ({
    height,
    min_height: height,
    menubar: false,
    branding: false,
    promotion: false,
    elementpath: false,
    skin: false,
    content_css: false,
    plugins: 'lists link table code autoresize autolink advlist',
    toolbar: readOnly
      ? false
      : 'undo redo | blocks fontfamily fontsize | bold italic underline | alignleft aligncenter alignright | bullist numlist | link table | removeformat code',
    readonly: readOnly,
    block_formats: 'Paragraph=p; Heading 1=h1; Heading 2=h2; Heading 3=h3; Quote=blockquote',
    font_family_formats: 'Times New Roman=times new roman,times,serif; Arial=arial,helvetica,sans-serif; Tahoma=tahoma,arial,helvetica,sans-serif; Courier New=courier new,courier,monospace',
    font_size_formats: '10px 11px 12px 13px 14px 15px 16px 18px 20px 24px 28px 32px',
    font_size_input_default_unit: 'px',
    content_style: `body { font-family: 'Times New Roman', serif; font-size: 15px; line-height: 1.65; color: #172033; padding: 22px; min-height: ${Math.max(420, height - 88)}px; } h1 { text-align: center; font-size: 20px; } h2 { font-size: 17px; margin-top: 24px; } table { width: 100%; border-collapse: collapse; } td, th { border: 1px solid #cbd5e1; padding: 7px; }`,
  }), [readOnly, height])

  return (
    <Editor init={init} licenseKey="gpl" value={value || ''} onEditorChange={onChange} />
  )
}
