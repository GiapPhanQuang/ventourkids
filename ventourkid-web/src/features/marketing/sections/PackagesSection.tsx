import { ArrowRight } from 'lucide-react'
import { motion, useReducedMotion, useScroll, useSpring, useTransform } from 'motion/react'
import { useRef } from 'react'

import SectionLabel from '../components/SectionLabel'
import { fadeUp, packageCards, volcanoImage } from '../data/landingData'

const imageSpring = {
  damping: 32,
  mass: 0.28,
  stiffness: 100,
}

function PackagesSection() {
  const sectionRef = useRef<HTMLElement>(null)
  const reduceMotion = useReducedMotion()
  const { scrollYProgress } = useScroll({
    target: sectionRef,
    offset: ['start end', 'end start'],
  })
  const smoothProgress = useSpring(scrollYProgress, imageSpring)
  const imageY = useTransform(smoothProgress, [0, 1], [-42, 42])
  const imageScale = useTransform(smoothProgress, [0, 1], [1.08, 1.02])

  return (
    <motion.section
      {...fadeUp}
      className="flex min-h-screen items-center py-20 lg:py-24"
      id="packages"
      ref={sectionRef}
    >
      <div className="mx-auto w-full max-w-[1120px] px-5">
        <SectionLabel>Bromo Tours</SectionLabel>
        <div className="mx-auto max-w-[980px] text-center">
          <h2 className="text-[clamp(46px,8vw,86px)] font-medium leading-none tracking-tight text-neutral-950">
            Discover the Best Bromo <span className="text-neutral-500">Adventures</span>
            <br />
            for Every Kind of Traveler
          </h2>
          <p className="mx-auto mt-6 max-w-[720px] text-lg leading-8 text-neutral-500">
            Carefully crafted tour packages for every traveler whether you're chasing sunrise views, volcanic trails, or night-sky magic.
          </p>
        </div>
        <div className="mt-12 grid gap-5 lg:grid-cols-[1.35fr_1fr_1fr]">
          <motion.article className="relative min-h-[420px] overflow-hidden rounded-[22px] lg:row-span-2 lg:min-h-[560px]" whileHover={{ y: -8 }}>
            <motion.img
              alt="Bromo landscape"
              className="absolute inset-0 size-full object-cover"
              src={volcanoImage}
              style={reduceMotion ? undefined : { scale: imageScale, y: imageY }}
            />
            <div className="absolute inset-0 bg-gradient-to-t from-black/55 via-transparent to-transparent" />
            <h3 className="absolute bottom-10 left-8 max-w-[360px] text-[clamp(34px,4vw,46px)] font-light leading-tight text-white">
              Discover the Untamed Beauty of Bromo
            </h3>
          </motion.article>
          {packageCards.map((card) => (
            <motion.article className="group" key={card.title} whileHover={{ y: -8 }}>
              <img alt={card.title} className="h-[220px] w-full rounded-[16px] object-cover" src={card.image} />
              <h3 className="mt-4 text-xl font-semibold">{card.title}</h3>
              <p className="mt-3 min-h-[46px] text-sm leading-6 text-neutral-500">{card.description}</p>
              <div className="mt-5 flex items-center justify-between gap-4">
                <p className="text-xl font-medium">{card.price} / person</p>
                <motion.a
                  aria-label={`Book ${card.title}`}
                  className="inline-flex shrink-0 items-center gap-3 rounded-full border border-neutral-200 px-5 py-3 text-sm"
                  href="/login"
                  whileHover={{ scale: 1.04 }}
                  whileTap={{ scale: 0.98 }}
                >
                  Book Now <ArrowRight size={16} />
                </motion.a>
              </div>
            </motion.article>
          ))}
        </div>
      </div>
    </motion.section>
  )
}

export default PackagesSection
