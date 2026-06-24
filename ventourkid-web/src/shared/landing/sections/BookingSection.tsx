import { Sparkles } from 'lucide-react'
import { motion, useReducedMotion, useScroll, useSpring, useTransform } from 'motion/react'
import { useRef } from 'react'

import MarketingPillButton from '../components/MarketingPillButton'
import { bookingSteps, fadeUp, mountainImage } from '../data/landingData'

const imageSpring = {
  damping: 32,
  mass: 0.28,
  stiffness: 100,
}

function BookingSection() {
  const sectionRef = useRef<HTMLElement>(null)
  const reduceMotion = useReducedMotion()
  const { scrollYProgress } = useScroll({
    target: sectionRef,
    offset: ['start end', 'end start'],
  })
  const smoothProgress = useSpring(scrollYProgress, imageSpring)
  const imageY = useTransform(smoothProgress, [0, 1], [-36, 36])
  const imageScale = useTransform(smoothProgress, [0, 1], [1.08, 1.02])

  return (
    <motion.section
      {...fadeUp}
      className="flex min-h-screen items-center py-20 lg:py-24"
      id="how-it-works"
      ref={sectionRef}
    >
      <div className="mx-auto w-full max-w-[1060px] px-5">
        <h2 className="text-center text-[clamp(46px,8vw,86px)] font-medium leading-none tracking-tight">How to Book Your Tour</h2>
        <div className="mx-auto mt-10 flex max-w-[940px] flex-wrap justify-center gap-5 text-base text-neutral-500 md:justify-between">
          {['Exploration', 'Sunrise Explorer', 'Tour Guide', 'Adventure', 'Sunrise Viewing', 'Private Bromo'].map((item) => (
            <span className="inline-flex items-center gap-2" key={item}>
              <Sparkles size={16} /> {item}
            </span>
          ))}
        </div>
        <div className="mt-14 grid items-center gap-8 md:grid-cols-[1fr_1fr]">
          <div className="relative overflow-hidden rounded-[24px]">
            <motion.img
              alt="Guide overlooking Bromo"
              className="h-[500px] w-full object-cover"
              src={mountainImage}
              style={reduceMotion ? undefined : { scale: imageScale, y: imageY }}
            />
            <div className="absolute bottom-0 left-5 right-5 flex items-center justify-between gap-4 rounded-t-[18px] bg-white/20 p-5 text-white backdrop-blur-md">
              <p className="max-w-[280px] text-base leading-7">
                Plan your Mount Bromo adventure in minutes with our simple and secure
              </p>
              <MarketingPillButton>Book now</MarketingPillButton>
            </div>
          </div>
          <div>
            <p className="text-lg text-neutral-500">How it works</p>
            <h3 className="mt-4 text-[36px] font-semibold leading-tight">Book Tour in 4 Easy Steps</h3>
            <div className="mt-8 space-y-5">
              {bookingSteps.map(([title, description], index) => (
                <motion.div
                  className={`flex gap-5 rounded-[18px] p-5 ${index === 0 ? 'bg-neutral-100' : 'bg-white'}`}
                  key={title}
                  whileHover={{ y: -5 }}
                >
                  <span className="grid size-12 shrink-0 place-items-center rounded-xl bg-white text-xl shadow-sm">
                    {index + 1}
                  </span>
                  <div>
                    <h4 className="text-xl font-semibold">{title}</h4>
                    <p className="mt-2 text-base leading-7 text-neutral-500">{description}</p>
                  </div>
                </motion.div>
              ))}
            </div>
          </div>
        </div>
      </div>
    </motion.section>
  )
}

export default BookingSection
