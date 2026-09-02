import { FACE_CONSENT_NOTICE } from '../faceConsentNotice'

export default function FaceConsentLegalNotice({
  snapshotText,
  useStructured = true,
}) {
  if (!useStructured) {
    return (
      <p className="whitespace-pre-line text-sm leading-6 text-slate-600">
        {snapshotText}
      </p>
    )
  }

  return (
    <div className="max-h-80 space-y-3 overflow-y-auto rounded-lg border border-slate-100 bg-slate-50 p-3 text-sm leading-6 text-slate-700">
      <p>{FACE_CONSENT_NOTICE.legalBasis}</p>
      {FACE_CONSENT_NOTICE.sections.map((section) => (
        <section key={section.title}>
          <h3 className="font-semibold text-slate-900">{section.title}</h3>
          {(section.paragraphs || []).map((paragraph) => (
            <p key={paragraph} className="mt-1">{paragraph}</p>
          ))}
          {section.bullets?.length ? (
            <ul className="mt-1 list-disc space-y-1 pl-5">
              {section.bullets.map((bullet) => (
                <li key={bullet}>{bullet}</li>
              ))}
            </ul>
          ) : null}
          {section.after ? <p className="mt-1">{section.after}</p> : null}
        </section>
      ))}
    </div>
  )
}
