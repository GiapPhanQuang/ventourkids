import { Star } from 'lucide-react'
import { motion } from 'motion/react'

import SectionLabel from '../components/SectionLabel'
import { fadeUp, testimonials } from '../data/landingData'

function TestimonialsSection() {
  return (
    <motion.section {...fadeUp} className="overflow-hidden py-24">
      <SectionLabel>Captured Memories</SectionLabel>
      <div className="mx-auto max-w-[620px] text-center">
        <h2 className="text-[44px] font-medium leading-tight">Capture Your Mount Bromo Journey Forever</h2>
        <p className="mt-5 text-base leading-7 text-neutral-500">
          Relive every sunrise, trail, and volcanic moment with professional photo and video documentation crafted to preserve your adventure beautifully.
        </p>
      </div>
      <div className="mt-20 flex min-w-max justify-center gap-4 px-0">
        {testimonials.map((card) => (
          <motion.article
            className={`w-[250px] overflow-hidden rounded-[13px] bg-white shadow-[0_22px_42px_rgba(0,0,0,0.08)] ${card.rotate}`}
            key={card.name}
            whileHover={{ y: -10, rotate: 0 }}
          >
            <img alt={card.name} className="h-[260px] w-full object-cover" src={card.image} />
            <div className="p-4">
              <div className="flex gap-1 text-amber-400">
                {Array.from({ length: 5 }).map((_, index) => (
                  <Star fill="currentColor" key={index} size={16} />
                ))}
              </div>
              <h3 className="mt-3 text-lg font-medium">{card.name}</h3>
              <p className="mt-2 text-xs leading-5 text-neutral-500">{card.quote}</p>
            </div>
          </motion.article>
        ))}
      </div>
    </motion.section>
  )
}

export default TestimonialsSection
