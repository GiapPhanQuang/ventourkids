import { Camera, Compass, Video, X } from 'lucide-react'
import { motion } from 'motion/react'

import BrandLogo from '../components/BrandLogo'
import MarketingPillButton from '../components/MarketingPillButton'
import { fadeUp, heroImage } from '../data/landingData'

function FooterSection() {
  return (
    <motion.footer {...fadeUp} className="mb-4 w-full bg-white pb-16" id="contact">
      <div className="relative min-h-[620px] w-full overflow-hidden md:min-h-screen">
        <img alt="Bromo magic" className="absolute inset-0 size-full object-cover" src={heroImage} />
        <div className="absolute inset-0 bg-black/40" />
        <div className="relative z-10 flex min-h-[620px] flex-col items-center justify-center px-5 text-center text-white md:min-h-screen md:px-6">
          <h2 className="max-w-[980px] text-4xl font-semibold leading-tight tracking-normal sm:text-5xl md:text-6xl lg:text-[86px] lg:leading-none">Experience the Magic of Mount Bromo Today</h2>
          <p className="mt-5 max-w-[620px] text-base leading-7 text-white/90 sm:mt-6 sm:text-lg sm:leading-8">
            Discover breathtaking views, volcanic landscapes, and unforgettable moments in one of Indonesia's most iconic destinations.
          </p>
          <div className="mt-8">
            <MarketingPillButton>Reserve Your Tour Now</MarketingPillButton>
          </div>
        </div>
      </div>
      <div className="mx-auto mt-14 grid max-w-[940px] gap-10 px-5 sm:px-8 md:mt-24 md:grid-cols-[1.35fr_.55fr_.9fr_1.35fr]">
        <div>
          <BrandLogo />
          <p className="mt-6 max-w-[270px] text-sm leading-6 text-neutral-500">
            We provide curated Mount Bromo travel experiences with expert local guides, safe transportation, and unforgettable sunrise moments.
          </p>
        </div>
        <div>
          <h3 className="text-base font-medium">Quick Links</h3>
          <div className="mt-5 grid gap-3 text-sm text-neutral-500">
            {['Home', 'Packages', 'Gallery', 'How it works'].map((item) => (
              <a href="#home" key={item}>
                {item}
              </a>
            ))}
          </div>
        </div>
        <div>
          <h3 className="text-base font-medium">Contact Info</h3>
          <div className="mt-5 grid gap-3 text-sm text-neutral-500">
            <span>hello@ventourkids.com</span>
            <span>+62 8XX XXXX XXX</span>
            <span>East Java, Indonesia</span>
          </div>
        </div>
        <div>
          <div className="flex flex-col gap-2 rounded-[18px] border border-neutral-200 p-2 sm:flex-row sm:rounded-full">
            <input className="min-h-11 min-w-0 flex-1 bg-transparent px-4 text-sm outline-none" placeholder="Enter your email address" />
            <motion.button className="rounded-full bg-neutral-950 px-6 py-3 text-sm text-white" whileHover={{ scale: 1.04 }}>
              Subscribe
            </motion.button>
          </div>
          <div className="mt-10 flex justify-center gap-4">
            {[Video, Compass, Camera, X].map((Icon, index) => (
              <button className="grid size-10 place-items-center rounded-full border border-neutral-200" key={index}>
                <Icon size={17} />
              </button>
            ))}
          </div>
        </div>
      </div>
      <div className="mx-auto mt-16 max-w-[940px] border-t border-neutral-100 px-8 pt-8 text-center text-sm">
        (c) 2026 VentourKids. All rights reserved.
      </div>
    </motion.footer>
  )
}

export default FooterSection
