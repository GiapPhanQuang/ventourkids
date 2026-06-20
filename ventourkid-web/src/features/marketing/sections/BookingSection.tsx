import { Sparkles } from 'lucide-react'
import { motion } from 'motion/react'

import MarketingPillButton from '../components/MarketingPillButton'
import { bookingSteps, fadeUp, mountainImage } from '../data/landingData'

function BookingSection() {
  return (
    <motion.section {...fadeUp} className="mx-auto max-w-[940px] py-20" id="how-it-works">
      <h2 className="text-center text-[86px] font-medium leading-none tracking-tight">How to Book Your Tour</h2>
      <div className="mt-10 flex flex-wrap justify-between gap-5 text-sm text-neutral-500">
        {['Exploration', 'Sunrise Explorer', 'Tour Guide', 'Adventure', 'Sunrise Viewing', 'Private Bromo'].map((item) => (
          <span className="inline-flex items-center gap-2" key={item}>
            <Sparkles size={15} /> {item}
          </span>
        ))}
      </div>
      <div className="mt-16 grid items-center gap-8 md:grid-cols-[1fr_1fr]">
        <div className="relative overflow-hidden rounded-[24px]">
          <img alt="Guide overlooking Bromo" className="h-[470px] w-full object-cover" src={mountainImage} />
          <div className="absolute bottom-0 left-5 right-5 flex items-center justify-between rounded-t-[18px] bg-white/20 p-5 text-white backdrop-blur-md">
            <p className="max-w-[260px] text-sm leading-6">
              Plan your Mount Bromo adventure in minutes with our simple and secure
            </p>
            <MarketingPillButton>Book now</MarketingPillButton>
          </div>
        </div>
        <div>
          <p className="text-base text-neutral-500">How it works</p>
          <h3 className="mt-4 text-[30px] font-semibold">Book Tour in 4 Easy Steps</h3>
          <div className="mt-10 space-y-6">
            {bookingSteps.map(([title, description], index) => (
              <motion.div
                className={`flex gap-5 rounded-[18px] p-4 ${index === 0 ? 'bg-neutral-100' : 'bg-white'}`}
                key={title}
                whileHover={{ y: -5 }}
              >
                <span className="grid size-11 shrink-0 place-items-center rounded-xl bg-white text-xl shadow-sm">
                  {index + 1}
                </span>
                <div>
                  <h4 className="text-xl font-semibold">{title}</h4>
                  <p className="mt-2 text-sm leading-6 text-neutral-500">{description}</p>
                </div>
              </motion.div>
            ))}
          </div>
        </div>
      </div>
    </motion.section>
  )
}

export default BookingSection
