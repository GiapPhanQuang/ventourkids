import { motion } from 'motion/react'
import { useRef } from 'react'

import AppDownloadShowcase from '../components/AppDownloadShowcase'
import SectionLabel from '../components/SectionLabel'
import { fadeUp } from '../data/landingData'

function AppDownloadSection() {
  const sectionRef = useRef<HTMLElement>(null)

  return (
    <motion.section
      {...fadeUp}
      className="relative overflow-hidden py-16 md:min-h-screen md:py-20 lg:py-24"
      id="mobile-app"
      ref={sectionRef}
    >
      <div
        aria-hidden
        className="pointer-events-none absolute inset-0 bg-[radial-gradient(circle_at_20%_20%,rgba(186,230,253,0.45),transparent_42%),radial-gradient(circle_at_80%_10%,rgba(254,215,170,0.35),transparent_38%),linear-gradient(180deg,#f8fbff_0%,#ffffff_55%,#f7f7f7_100%)]"
      />
      <div
        aria-hidden
        className="pointer-events-none absolute -left-24 top-24 size-72 rounded-full bg-sky-200/30 blur-3xl"
      />
      <div
        aria-hidden
        className="pointer-events-none absolute -right-16 bottom-16 size-80 rounded-full bg-orange-200/25 blur-3xl"
      />

      <div className="relative mx-auto w-full max-w-[1100px] px-5">
        <SectionLabel>Ứng dụng mobile</SectionLabel>

        <div className="mx-auto max-w-[860px] text-center">
          <h2 className="text-4xl font-medium leading-tight tracking-normal sm:text-5xl md:text-6xl lg:text-[72px] lg:leading-none">
            Ứng dụng của chúng tôi
          </h2>
          <p className="mx-auto mt-5 max-w-[720px] text-base leading-7 text-neutral-500 sm:mt-6 sm:text-lg sm:leading-8">
            VentourKids trên điện thoại — dành cho phụ huynh, giáo viên và hướng dẫn viên theo dõi
            hành trình an toàn, minh bạch trên mọi chuyến tour.
          </p>
        </div>

        <div className="mt-12 lg:mt-16">
          <AppDownloadShowcase scrollRef={sectionRef} />
        </div>
      </div>
    </motion.section>
  )
}

export default AppDownloadSection
