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
      className={`inline-flex min-h-11 items-center gap-2 whitespace-nowrap rounded-full border py-2 pl-4 pr-2 text-sm transition sm:gap-3 sm:pl-5 ${
        dark
          ? 'border-neutral-950 bg-neutral-950 !text-white'
          : 'border-white/50 bg-white/20 !text-white backdrop-blur-md'
      }`}
    >
      {children}
      <span className="grid size-8 shrink-0 place-items-center rounded-full bg-white text-black sm:size-9">
        <ArrowUpRight className="size-4 sm:size-[18px]" />
      </span>
    </motion.a>
  )
}

export default MarketingPillButton
