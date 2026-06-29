import { Star } from 'lucide-react'
import { motion, useReducedMotion, useScroll, useSpring, useTransform } from 'motion/react'
import { useRef } from 'react'

import SectionLabel from '../components/SectionLabel'
import { fadeUp, testimonials } from '../data/landingData'

const rowSpring = {
  damping: 30,
  mass: 0.28,
  stiffness: 95,
}

function TestimonialsSection() {
  const sectionRef = useRef<HTMLElement>(null)
  const reduceMotion = useReducedMotion()
  const { scrollYProgress } = useScroll({
    target: sectionRef,
    offset: ['start end', 'end start'],
  })
  const smoothProgress = useSpring(scrollYProgress, rowSpring)
  const rowX = useTransform(smoothProgress, [0, 1], [-76, 44])

  return (
    <motion.section
      {...fadeUp}
      className="flex flex-col justify-center overflow-hidden py-16 md:min-h-screen md:py-20 lg:py-24"
      ref={sectionRef}
    >
      <div>
        <SectionLabel>Captured Memories</SectionLabel>
        <div className="mx-auto max-w-[980px] px-5 text-center">
          <h2 className="text-4xl font-medium leading-tight tracking-normal sm:text-5xl md:text-6xl lg:text-[86px] lg:leading-none">Capture Your Mount Bromo Journey Forever</h2>
          <p className="mx-auto mt-5 max-w-[720px] text-base leading-7 text-neutral-500 sm:mt-6 sm:text-lg sm:leading-8">
            Relive every sunrise, trail, and volcanic moment with professional photo and video documentation crafted to preserve your adventure beautifully.
          </p>
        </div>
        <div className="landing-gallery-scroll mt-10 overflow-x-auto px-5 pb-4 sm:mt-16 lg:mt-20">
          <motion.div
            className="flex min-w-max justify-start gap-5 lg:justify-center"
            style={reduceMotion ? undefined : { x: rowX }}
          >
            {testimonials.map((card) => (
              <motion.article
                className={`w-[250px] overflow-hidden rounded-[16px] bg-white shadow-[0_22px_42px_rgba(0,0,0,0.08)] sm:w-[280px] ${card.rotate}`}
                key={card.name}
                whileHover={{ y: -10, rotate: 0 }}
              >
                <img alt={card.name} className="h-[250px] w-full object-cover sm:h-[290px]" src={card.image} />
                <div className="p-5">
                  <div className="flex gap-1 text-amber-400">
                    {Array.from({ length: 5 }).map((_, index) => (
                      <Star fill="currentColor" key={index} size={17} />
                    ))}
                  </div>
                  <h3 className="mt-3 text-xl font-medium">{card.name}</h3>
                  <p className="mt-2 text-sm leading-6 text-neutral-500">{card.quote}</p>
                </div>
              </motion.article>
            ))}
          </motion.div>
        </div>
      </div>
    </motion.section>
  )
}

export default TestimonialsSection
