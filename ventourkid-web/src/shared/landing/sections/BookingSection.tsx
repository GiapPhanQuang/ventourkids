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

const highlights = [
  'Di sản',
  'STEM',
  'Ngoài trời',
  'Làng nghề',
  'An toàn',
  'Nhà trường',
]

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
      className="flex items-center py-16 md:min-h-screen md:py-20 lg:py-24"
      id="how-it-works"
      ref={sectionRef}
    >
      <div className="mx-auto w-full max-w-[1060px] px-5">
        <h2 className="text-center text-4xl font-medium leading-tight tracking-normal sm:text-5xl md:text-6xl lg:text-[86px] lg:leading-none">
          Cách đặt tour với nhà trường
        </h2>
        <div className="mx-auto mt-8 flex max-w-[940px] flex-wrap justify-center gap-x-5 gap-y-3 text-sm text-neutral-500 sm:mt-10 sm:text-base md:justify-between">
          {highlights.map((item) => (
            <span className="inline-flex items-center gap-2" key={item}>
              <Sparkles size={16} /> {item}
            </span>
          ))}
        </div>
        <div className="mt-10 grid items-center gap-8 md:mt-14 md:grid-cols-[1fr_1fr]">
          <div className="relative overflow-hidden rounded-[18px] sm:rounded-[24px]">
            <motion.img
              alt="Học sinh tham gia tour trải nghiệm"
              className="h-[360px] w-full object-cover sm:h-[500px]"
              src={mountainImage}
              style={reduceMotion ? undefined : { scale: imageScale, y: imageY }}
            />
            <div className="absolute bottom-0 left-3 right-3 flex flex-col items-start gap-4 rounded-t-[16px] bg-white/20 p-4 text-white backdrop-blur-md sm:left-5 sm:right-5 sm:flex-row sm:items-center sm:justify-between sm:rounded-t-[18px] sm:p-5">
              <p className="max-w-[280px] text-sm leading-6 sm:text-base sm:leading-7">
                Chọn gói đã công bố và gửi yêu cầu đặt tour chỉ trong vài phút.
              </p>
              <MarketingPillButton href="/tour-packages">Xem gói tour</MarketingPillButton>
            </div>
          </div>
          <div>
            <p className="text-lg text-neutral-500">Quy trình</p>
            <h3 className="mt-4 text-3xl font-semibold leading-tight sm:text-[36px]">
              4 bước đặt tour
            </h3>
            <div className="mt-8 space-y-5">
              {bookingSteps.map(([title, description], index) => (
                <motion.div
                  className={`flex gap-4 rounded-[16px] p-4 sm:gap-5 sm:rounded-[18px] sm:p-5 ${index === 0 ? 'bg-neutral-100' : 'bg-white'}`}
                  key={title}
                  whileHover={{ y: -5 }}
                >
                  <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-white text-base shadow-sm sm:size-12 sm:text-xl">
                    {index + 1}
                  </span>
                  <div>
                    <h4 className="text-lg font-semibold sm:text-xl">{title}</h4>
                    <p className="mt-2 text-sm leading-6 text-neutral-500 sm:text-base sm:leading-7">{description}</p>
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
