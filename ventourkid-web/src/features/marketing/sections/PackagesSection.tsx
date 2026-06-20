import { ArrowRight } from 'lucide-react'
import { motion } from 'motion/react'

import SectionLabel from '../components/SectionLabel'
import { fadeUp, packageCards, volcanoImage } from '../data/landingData'

function PackagesSection() {
  return (
    <motion.section {...fadeUp} className="mx-auto max-w-[1000px] py-20" id="packages">
      <SectionLabel>Bromo Tours</SectionLabel>
      <div className="mx-auto max-w-[760px] text-center">
        <h2 className="text-[44px] font-medium leading-tight text-neutral-950">
          Discover the Best Bromo <span className="text-neutral-500">Adventures</span>
          <br />
          for Every Kind of Traveler
        </h2>
        <p className="mt-5 text-base leading-7 text-neutral-500">
          Carefully crafted tour packages for every traveler whether you're chasing sunrise views, volcanic trails, or night-sky magic.
        </p>
      </div>
      <div className="mt-16 grid gap-5 md:grid-cols-[1.45fr_1fr_1fr]">
        <motion.article className="relative row-span-2 min-h-[760px] overflow-hidden rounded-[22px]" whileHover={{ y: -8 }}>
          <img alt="Bromo landscape" className="absolute inset-0 size-full object-cover" src={volcanoImage} />
          <div className="absolute inset-0 bg-gradient-to-t from-black/55 via-transparent to-transparent" />
          <h3 className="absolute bottom-12 left-10 max-w-[330px] text-[38px] font-light leading-tight text-white">
            Discover the Untamed Beauty of Bromo
          </h3>
        </motion.article>
        {packageCards.map((card) => (
          <motion.article className="group" key={card.title} whileHover={{ y: -8 }}>
            <img alt={card.title} className="h-[240px] w-full rounded-[16px] object-cover" src={card.image} />
            <h3 className="mt-4 text-lg font-semibold">{card.title}</h3>
            <p className="mt-3 min-h-[46px] text-sm leading-6 text-neutral-500">{card.description}</p>
            <div className="mt-5 flex items-center justify-between">
              <p className="text-xl font-medium">{card.price} / person</p>
              <motion.button
                className="inline-flex items-center gap-3 rounded-full border border-neutral-200 px-5 py-3 text-sm"
                whileHover={{ scale: 1.04 }}
              >
                Book Now <ArrowRight size={16} />
              </motion.button>
            </div>
          </motion.article>
        ))}
      </div>
    </motion.section>
  )
}

export default PackagesSection
