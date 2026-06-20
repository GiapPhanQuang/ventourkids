import { ArrowLeft, ArrowRight, ArrowUpRight } from 'lucide-react'
import { motion } from 'motion/react'

import SectionLabel from '../components/SectionLabel'
import { fadeUp, moments } from '../data/landingData'

function MomentsSection() {
  return (
    <motion.section {...fadeUp} className="overflow-hidden py-24" id="gallery">
      <SectionLabel>Pure Adventure</SectionLabel>
      <div className="mx-auto max-w-[620px] text-center">
        <h2 className="text-[48px] font-medium leading-tight text-neutral-950">
          Unforgettable <span className="text-neutral-500">Moments</span> in the Heart of Mount Bromo
        </h2>
        <p className="mt-5 text-base leading-7 text-neutral-500">
          Experience breathtaking sunrises, explore volcanic landscapes, and create memories at one of Indonesia's most iconic destinations.
        </p>
      </div>
      <div className="mt-16 flex min-w-max items-end gap-4 px-4">
        {moments.map((moment, index) => (
          <motion.article
            className={`${moment.wide ? 'w-[290px]' : 'w-[250px]'} overflow-hidden rounded-[18px] bg-white shadow-sm`}
            key={moment.title}
            whileHover={{ y: -8 }}
          >
            <img
              alt={moment.title}
              className={`${index % 2 === 0 ? 'h-[330px]' : 'h-[270px]'} w-full object-cover`}
              src={moment.image}
            />
            {moment.wide && (
              <div className="relative p-4 pr-14">
                <h3 className="text-sm font-medium">{moment.title}</h3>
                <p className="mt-2 text-xs leading-5 text-neutral-500">{moment.description}</p>
                <button className="absolute right-4 top-5 grid size-9 place-items-center rounded-full border border-neutral-200">
                  <ArrowUpRight size={15} />
                </button>
              </div>
            )}
          </motion.article>
        ))}
      </div>
      <div className="mx-auto mt-12 flex max-w-[560px] items-center justify-center gap-8">
        <button className="grid size-12 place-items-center rounded-full border border-neutral-200">
          <ArrowLeft size={18} />
        </button>
        <div className="h-1 w-[400px] rounded-full bg-neutral-100">
          <div className="h-1 w-[160px] rounded-full bg-neutral-950" />
        </div>
        <button className="grid size-12 place-items-center rounded-full border border-neutral-200">
          <ArrowRight size={18} />
        </button>
      </div>
    </motion.section>
  )
}

export default MomentsSection
