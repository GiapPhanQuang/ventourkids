import { ArrowUpRight } from 'lucide-react'
import { motion } from 'motion/react'
import type { ReactNode } from 'react'

function MarketingPillButton({
  children,
  dark = false,
  href = '/login',
}: {
  children: ReactNode
  dark?: boolean
  href?: string
}) {
  return (
    <motion.a
      href={href}
      whileHover={{ scale: 1.04 }}
      whileTap={{ scale: 0.98 }}
      className={`inline-flex items-center gap-3 rounded-full border py-2 pl-5 pr-2 text-sm transition ${
        dark
          ? 'border-neutral-950 bg-neutral-950 text-white'
          : 'border-white/50 bg-white/20 text-white backdrop-blur-md'
      }`}
    >
      {children}
      <span className="grid size-9 place-items-center rounded-full bg-white text-black">
        <ArrowUpRight size={18} />
      </span>
    </motion.a>
  )
}

export default MarketingPillButton
