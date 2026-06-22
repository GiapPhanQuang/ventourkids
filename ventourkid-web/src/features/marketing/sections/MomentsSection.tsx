import { ArrowLeft, ArrowRight, ArrowUpRight } from 'lucide-react'
import { motion } from 'motion/react'

import SectionLabel from '../components/SectionLabel'
import { fadeUp, moments } from '../data/landingData'

function MomentsSection() {
  return (
    <motion.section {...fadeUp} className="flex min-h-screen flex-col justify-center overflow-hidden py-20 lg:py-24" id="gallery">
      <div>
        <SectionLabel>Pure Adventure</SectionLabel>
        <div className="mx-auto max-w-[940px] px-5 text-center">
          <h2 className="text-[clamp(46px,8vw,86px)] font-medium leading-none tracking-tight text-neutral-950">
            Unforgettable <span className="text-neutral-500">Moments</span> in the Heart of Mount Bromo
          </h2>
          <p className="mx-auto mt-6 max-w-[680px] text-lg leading-8 text-neutral-500">
            Experience breathtaking sunrises, explore volcanic landscapes, and create memories at one of Indonesia's most iconic destinations.
          </p>
        </div>
        <div className="mt-16 overflow-x-auto px-4 pb-3">
          <div className="flex min-w-max items-end justify-center gap-4">
            {moments.map((moment, index) => (
              <motion.article
                className={`${moment.wide ? 'w-[310px]' : 'w-[270px]'} overflow-hidden rounded-[18px] bg-white shadow-sm`}
                key={moment.title}
                whileHover={{ y: -8 }}
              >
                <img
                  alt={moment.title}
                  className={`${index % 2 === 0 ? 'h-[350px]' : 'h-[290px]'} w-full object-cover`}
                  src={moment.image}
                />
                {moment.wide && (
                  <div className="relative p-4 pr-14">
                    <h3 className="text-base font-medium">{moment.title}</h3>
                    <p className="mt-2 text-sm leading-6 text-neutral-500">{moment.description}</p>
                    <button className="absolute right-4 top-5 grid size-9 place-items-center rounded-full border border-neutral-200">
                      <ArrowUpRight size={15} />
                    </button>
                  </div>
                )}
              </motion.article>
            ))}
          </div>
        </div>
        <div className="mx-auto mt-10 flex max-w-[560px] items-center justify-center gap-8 px-5">
          <button className="grid size-12 shrink-0 place-items-center rounded-full border border-neutral-200">
            <ArrowLeft size={18} />
          </button>
          <div className="h-1 w-full max-w-[400px] rounded-full bg-neutral-100">
            <div className="h-1 w-[40%] rounded-full bg-neutral-950" />
          </div>
          <button className="grid size-12 shrink-0 place-items-center rounded-full border border-neutral-200">
            <ArrowRight size={18} />
          </button>
        </div>
      </div>
    </motion.section>
  )
}

export default MomentsSection
