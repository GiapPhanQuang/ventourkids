import { Camera, Compass, Video, X } from 'lucide-react'
import { motion } from 'motion/react'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'

import BrandLogo from '../components/BrandLogo'
import MarketingPillButton from '../components/MarketingPillButton'
import { getPublicContactSite } from '../api/contactSiteApi'
import { CONTACT_SITE_DEFAULTS } from '../data/contactSiteDefaults'
import { fadeUp, heroImage } from '../data/landingData'

const quickLinks = [
  { label: 'Trang chủ', href: '#home' },
  { label: 'Gói tour', href: '#packages' },
  { label: 'Tin tức', href: '#blog' },
  { label: 'Cách đặt tour', href: '#how-it-works' },
  { label: 'Ứng dụng mobile', href: '#mobile-app' },
  { label: 'Liên hệ', href: '/contact' },
]

function FooterSection() {
  const [contact, setContact] = useState(CONTACT_SITE_DEFAULTS)

  useEffect(() => {
    let cancelled = false
    ;(async () => {
      try {
        const data = await getPublicContactSite()
        if (!cancelled && data) {
          setContact({ ...CONTACT_SITE_DEFAULTS, ...data })
        }
      } catch {
        /* keep defaults */
      }
    })()
    return () => {
      cancelled = true
    }
  }, [])

  return (
    <motion.footer {...fadeUp} className="mb-4 w-full bg-white pb-16" id="contact">
      <div className="relative min-h-[620px] w-full overflow-hidden md:min-h-screen">
        <img alt="Hành trình trải nghiệm VentourKids" className="absolute inset-0 size-full object-cover" src={heroImage} />
        <div className="absolute inset-0 bg-black/40" />
        <div className="relative z-10 flex min-h-[620px] flex-col items-center justify-center px-5 text-center text-white md:min-h-screen md:px-6">
          <h2 className="max-w-[980px] text-4xl font-semibold leading-tight tracking-normal sm:text-5xl md:text-6xl lg:text-[72px] lg:leading-none">
            Sẵn sàng tổ chức tour trải nghiệm cho học sinh?
          </h2>
          <p className="mt-5 max-w-[620px] text-base leading-7 text-white/90 sm:mt-6 sm:text-lg sm:leading-8">
            Xem các gói đã công bố, chọn lịch trình phù hợp khối lớp và gửi yêu cầu đặt tour qua VentourKids.
          </p>
          <div className="mt-8 flex flex-wrap items-center justify-center gap-3">
            <MarketingPillButton href="/tour-packages">Xem gói tour ngay</MarketingPillButton>
            <MarketingPillButton href="/contact">Liên hệ tư vấn</MarketingPillButton>
          </div>
        </div>
      </div>
      <div className="mx-auto mt-14 grid max-w-[940px] gap-10 px-5 sm:px-8 md:mt-24 md:grid-cols-[1.35fr_.55fr_.9fr_1.35fr]">
        <div>
          <BrandLogo />
          <p className="mt-6 max-w-[270px] text-sm leading-6 text-neutral-500">
            Nền tảng hỗ trợ nhà trường tổ chức tour trải nghiệm an toàn, lịch trình rõ ràng và vận hành minh bạch.
          </p>
        </div>
        <div>
          <h3 className="text-base font-medium">Liên kết</h3>
          <div className="mt-5 grid gap-3 text-sm text-neutral-500">
            {quickLinks.map((item) =>
              item.href.startsWith('/') ? (
                <Link className="hover:!text-neutral-800" to={item.href} key={item.label}>
                  {item.label}
                </Link>
              ) : (
                <a className="hover:!text-neutral-800" href={item.href} key={item.label}>
                  {item.label}
                </a>
              ),
            )}
          </div>
        </div>
        <div>
          <h3 className="text-base font-medium">Liên hệ</h3>
          <div className="mt-5 grid gap-3 text-sm text-neutral-500">
            {contact.email ? (
              <a className="hover:!text-neutral-800" href={`mailto:${contact.email}`}>
                {contact.email}
              </a>
            ) : null}
            {contact.phone ? <span>{contact.phone}</span> : null}
            <span>{contact.address}</span>
            <Link className="hover:!text-neutral-800" to="/contact">
              Trang liên hệ
            </Link>
            <Link className="hover:!text-neutral-800" to="/blog">
              Tin tức & thông báo
            </Link>
          </div>
        </div>
        <div>
          <div className="flex flex-col gap-2 rounded-[18px] border border-neutral-200 p-2 sm:flex-row sm:rounded-full">
            <input
              aria-label="Email nhận thông tin"
              className="min-h-11 min-w-0 flex-1 bg-transparent px-4 text-sm outline-none"
              placeholder="Email của bạn"
              type="email"
            />
            <motion.button
              className="rounded-full bg-neutral-950 px-6 py-3 text-sm !text-white"
              type="button"
              whileHover={{ scale: 1.04 }}
            >
              Đăng ký
            </motion.button>
          </div>
          <p className="mt-3 text-xs text-neutral-400">
            Form đăng ký sẽ kết nối hệ thống sau — hiện chưa gửi dữ liệu.
          </p>
          <div className="mt-8 flex justify-center gap-4">
            {[Video, Compass, Camera, X].map((Icon, index) => (
              <button
                aria-label="Mạng xã hội (sắp có)"
                className="grid size-10 place-items-center rounded-full border border-neutral-200"
                key={index}
                type="button"
              >
                <Icon size={17} />
              </button>
            ))}
          </div>
        </div>
      </div>
      <div className="mx-auto mt-16 max-w-[940px] border-t border-neutral-100 px-8 pt-8 text-center text-sm">
        © 2026 VentourKids. Bảo lưu mọi quyền.
      </div>
    </motion.footer>
  )
}

export default FooterSection
