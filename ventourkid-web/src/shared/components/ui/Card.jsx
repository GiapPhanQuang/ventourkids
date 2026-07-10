// Ported from 03-Design/ui_prototype/src/shared/components/Card.tsx
export default function Card({ children, className = '', padded = true, ...rest }) {
  return (
    <div className={`rounded-xl border border-neutral-200 bg-white ${padded ? 'p-5' : ''} ${className}`} {...rest}>
      {children}
    </div>
  )
}
