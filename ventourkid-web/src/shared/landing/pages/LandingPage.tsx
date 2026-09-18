import { useEffect } from 'react'

import BromoHero from '../components/BromoHero'
import BlogSection from '../sections/BlogSection'
import AppDownloadSection from '../sections/AppDownloadSection'
import BookingSection from '../sections/BookingSection'
import FooterSection from '../sections/FooterSection'
import PackagesSection from '../sections/PackagesSection'

function LandingPage() {
  useEffect(() => {
    document.documentElement.classList.add('landing-page-html')
    document.body.classList.add('landing-page-body')

    return () => {
      document.documentElement.classList.remove('landing-page-html')
      document.body.classList.remove('landing-page-body')
    }
  }, [])

  return (
    <main className="min-h-screen overflow-x-clip bg-[#efefef] font-sans text-neutral-950">
      <div className="bg-white">
        <BromoHero />
        <PackagesSection />
        <BlogSection />
        <BookingSection />
        <AppDownloadSection />
        <FooterSection />
      </div>
    </main>
  )
}

export default LandingPage
