import { useEffect } from 'react'

import BromoHero from '../components/BromoHero'
import BookingSection from '../sections/BookingSection'
import FooterSection from '../sections/FooterSection'
import MomentsSection from '../sections/MomentsSection'
import PackagesSection from '../sections/PackagesSection'
import TestimonialsSection from '../sections/TestimonialsSection'

function LandingPage() {
  useEffect(() => {
    document.body.classList.add('landing-page-body')

    return () => {
      document.body.classList.remove('landing-page-body')
    }
  }, [])

  return (
    <main className="min-h-screen overflow-x-hidden bg-[#efefef] font-sans text-neutral-950">
      <div className="bg-white">
        <BromoHero />
        <MomentsSection />
        <PackagesSection />
        <TestimonialsSection />
        <BookingSection />
        <FooterSection />
      </div>
    </main>
  )
}

export default LandingPage
