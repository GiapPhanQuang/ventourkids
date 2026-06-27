import { motion, useReducedMotion, useScroll, useSpring } from 'motion/react'

function ScrollProgress() {
  const reduceMotion = useReducedMotion()
  const { scrollYProgress } = useScroll()
  const scaleX = useSpring(scrollYProgress, {
    damping: 34,
    mass: 0.28,
    stiffness: 120,
  })

  if (reduceMotion) {
    return null
  }

  return (
    <motion.div
      aria-hidden="true"
      className="fixed left-0 top-0 z-[100] h-[3px] w-full origin-left bg-gradient-to-r from-[#f4a340] via-[#f7e6a8] to-[#6bbf8e]"
      style={{ scaleX }}
    />
  )
}

export default ScrollProgress
