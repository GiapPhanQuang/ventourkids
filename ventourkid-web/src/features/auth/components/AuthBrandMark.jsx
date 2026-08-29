import { Link } from 'react-router-dom'
import { motion } from 'motion/react'

import { BRAND_MARK_SRC } from '../../../shared/branding/brandAssets'

const fadeUpMotion = {
  hidden: { opacity: 0, y: 12 },
  show: { opacity: 1, y: 0, transition: { duration: 0.35, ease: 'easeOut' } },
}

/** Top-left brand link on auth shells (login / register). */
export function AuthCornerBrand({ className = '' }) {
  return (
    <motion.a
      aria-label="VentourKids trang chủ"
      className={`absolute left-6 top-6 z-20 flex items-center gap-3 text-white sm:left-8 sm:top-8 ${className}`}
      href="/"
      variants={fadeUpMotion}
      whileHover={{ y: -2 }}
    >
      <img
        alt=""
        aria-hidden="true"
        className="size-12 rounded-full border-2 border-white bg-white object-contain sm:size-14"
        src={BRAND_MARK_SRC}
      />
      <span className="text-[26px] font-bold leading-none tracking-tight">VentourKids</span>
    </motion.a>
  )
}

/** Logo block above auth card titles. */
export function AuthCardBrand({ className = '' }) {
  return (
    <Link
      aria-label="VentourKids trang chủ"
      className={`mb-6 inline-flex flex-col items-center gap-2 ${className}`}
      to="/"
    >
      <img
        alt="VentourKids"
        className="size-16 rounded-full object-contain sm:size-[4.5rem]"
        src={BRAND_MARK_SRC}
      />
      <span className="text-lg font-semibold tracking-tight text-neutral-900">VentourKids</span>
    </Link>
  )
}
