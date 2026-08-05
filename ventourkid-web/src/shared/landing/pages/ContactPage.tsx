import { useEffect, useState, useRef } from 'react'
import { Link } from 'react-router-dom'
import { ArrowUpRight, Clock, Mail, MapPin, Phone } from 'lucide-react'
import { motion, useReducedMotion, useScroll, useSpring, useTransform } from 'motion/react'

import BrandLogo from '../components/BrandLogo'
import MarketingPillButton from '../components/MarketingPillButton'
import { getPublicContactSite } from '../api/contactSiteApi'
import { CONTACT_SITE_DEFAULTS } from '../data/contactSiteDefaults'
import { fadeUp, heroImage } from '../data/landingData'

const rise = {
  hidden: { opacity: 0, y: 28 },
  show: {
    opacity: 1,
    y: 0,
    transition: { duration: 0.7, ease: 'easeOut' },
  },
}

const stagger = {
  hidden: {},
  show: { transition: { staggerChildren: 0.1 } },
}

function ContactPage() {
  const heroRef = useRef<HTMLElement>(null)
  const reduceMotion = useReducedMotion()
  const { scrollYProgress } = useScroll({
    target: heroRef,
    offset: ['start start', 'end start'],
  })
  const smooth = useSpring(scrollYProgress, { stiffness: 90, damping: 28, mass: 0.3 })
  const imageY = useTransform(smooth, [0, 1], [0, 80])
  const imageScale = useTransform(smooth, [0, 1], [1.06, 1])

  const [config, setConfig] = useState(CONTACT_SITE_DEFAULTS)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    document.documentElement.classList.add('landing-page-html')
    document.body.classList.add('landing-page-body')
    return () => {
      document.documentElement.classList.remove('landing-page-html')
      document.body.classList.remove('landing-page-body')
    }
  }, [])

  useEffect(() => {
    let cancelled = false
    ;(async () => {
      try {
        const data = await getPublicContactSite()
        if (!cancelled && data) {
          setConfig({ ...CONTACT_SITE_DEFAULTS, ...data })
        }
      } catch {
        if (!cancelled) setConfig(CONTACT_SITE_DEFAULTS)
      } finally {
        if (!cancelled) setLoading(false)
      }
    })()
    return () => {
      cancelled = true
    }
  }, [])

  return (
    <main className="min-h-screen overflow-x-clip bg-[#efefef] font-sans text-neutral-950">
      <section ref={heroRef} className="relative isolate min-h-[72vh] overflow-hidden md:min-h-[82vh]">
        <motion.img
          alt="Học sinh trong hành trình trải nghiệm VentourKids"
          className="absolute inset-0 size-full object-cover"
          src={heroImage}
          style={reduceMotion ? undefined : { y: imageY, scale: imageScale }}
        />
        <div className="absolute inset-0 bg-gradient-to-b from-black/55 via-black/40 to-black/70" />
        <div className="absolute inset-0 bg-[radial-gradient(ellipse_at_30%_20%,rgba(255,255,255,0.12),transparent_45%)]" />

        <motion.header
          className="relative z-20 mx-auto flex max-w-[1100px] items-center justify-between px-5 pt-5 sm:pt-8"
          initial="hidden"
          animate="show"
          variants={stagger}
        >
          <motion.div variants={rise}>
            <Link to="/home" aria-label="Về trang chủ">
              <BrandLogo light />
            </Link>
          </motion.div>
          <motion.nav
            className="hidden items-center gap-1 rounded-full border border-white/30 bg-white/10 p-1 text-sm text-white backdrop-blur-md md:flex"
            variants={rise}
          >
            <NavChip to="/home">Trang chủ</NavChip>
            <NavChip to="/tour-packages">Gói tour</NavChip>
            <NavChip to="/contact" active>
              Liên hệ
            </NavChip>
          </motion.nav>
          <motion.div className="md:hidden" variants={rise}>
            <Link className="text-sm text-white/90" to="/home">
              Trang chủ
            </Link>
          </motion.div>
        </motion.header>

        <motion.div
          className="relative z-10 mx-auto flex max-w-[1100px] flex-col justify-end px-5 pb-16 pt-24 sm:pb-20 sm:pt-28"
          initial="hidden"
          animate="show"
          variants={stagger}
        >
          <motion.p className="text-sm font-medium tracking-[0.22em] text-white/70 uppercase" variants={rise}>
            VentourKids
          </motion.p>
          <motion.h1
            className="mt-4 max-w-[820px] text-4xl font-semibold leading-[1.05] tracking-tight text-white sm:text-5xl md:text-6xl lg:text-[72px] lg:leading-none"
            variants={rise}
          >
            Liên hệ với chúng tôi
          </motion.h1>
          <motion.p
            className="mt-5 max-w-[540px] text-base leading-7 text-white/85 sm:text-lg sm:leading-8"
            variants={rise}
          >
            {loading
              ? 'Đang tải thông tin…'
              : config.introText ||
                'Nhà trường cần tư vấn lịch trình, an toàn và vận hành — hãy gọi hoặc gửi email cho đội ngũ VentourKids.'}
          </motion.p>
          <motion.div className="mt-8 flex flex-wrap items-center gap-3" variants={rise}>
            <MarketingPillButton href="/tour-packages">Xem gói tour</MarketingPillButton>
            <MarketingPillButton href="/register/school">Đăng ký đại diện trường</MarketingPillButton>
          </motion.div>
        </motion.div>
      </section>

      <section className="bg-white">
        <motion.div {...fadeUp} className="mx-auto max-w-[720px] px-5 py-16 md:py-24">
          <p className="text-sm font-medium tracking-[0.18em] text-neutral-400 uppercase">Thông tin liên hệ</p>
          <h2 className="mt-3 text-3xl font-semibold tracking-tight sm:text-4xl">Gọi hoặc gửi email trực tiếp</h2>
          <p className="mt-4 text-base leading-7 text-neutral-500">
            Chọn kênh phù hợp — email mở sẵn ứng dụng thư, hotline gọi ngay trên điện thoại.
          </p>

          <div className="mt-12 space-y-9">
            <ContactLine
              icon={Mail}
              label="Email tư vấn"
              value={config.email}
              href={config.email ? `mailto:${config.email}` : undefined}
              actionLabel="Gửi email"
            />
            {config.phone ? (
              <ContactLine
                icon={Phone}
                label="Hotline"
                value={config.phone}
                href={`tel:${config.phone.replace(/\s/g, '')}`}
                actionLabel="Gọi ngay"
              />
            ) : null}
            <ContactLine icon={MapPin} label="Địa chỉ" value={config.address} />
            {config.workingHours ? (
              <ContactLine icon={Clock} label="Giờ làm việc" value={config.workingHours} />
            ) : null}
          </div>

          {(config.supportEmail || config.privacyEmail) && (
            <div className="mt-12 border-t border-neutral-100 pt-8 text-sm text-neutral-500">
              {config.supportEmail ? (
                <p>
                  Hỗ trợ kỹ thuật:{' '}
                  <a
                    className="font-medium text-neutral-800 underline-offset-4 hover:underline"
                    href={`mailto:${config.supportEmail}`}
                  >
                    {config.supportEmail}
                  </a>
                </p>
              ) : null}
              {config.privacyEmail ? (
                <p className="mt-2">
                  Bảo mật dữ liệu:{' '}
                  <a
                    className="font-medium text-neutral-800 underline-offset-4 hover:underline"
                    href={`mailto:${config.privacyEmail}`}
                  >
                    {config.privacyEmail}
                  </a>
                </p>
              ) : null}
            </div>
          )}
        </motion.div>
      </section>

      <footer className="border-t border-neutral-200/80 bg-white">
        <div className="mx-auto flex max-w-[1100px] flex-col items-start justify-between gap-4 px-5 py-8 text-sm text-neutral-500 sm:flex-row sm:items-center">
          <BrandLogo />
          <p>© 2026 VentourKids</p>
          <Link className="hover:text-neutral-900" to="/home">
            Về trang chủ
          </Link>
        </div>
      </footer>
    </main>
  )
}

function NavChip({
  to,
  children,
  active = false,
}: {
  to: string
  children: string
  active?: boolean
}) {
  return (
    <Link
      to={to}
      className={`rounded-full px-4 py-2.5 transition ${
        active ? 'bg-white !text-neutral-950' : '!text-white hover:bg-white/15'
      }`}
    >
      {children}
    </Link>
  )
}

function ContactLine({
  icon: Icon,
  label,
  value,
  href,
  actionLabel,
}: {
  icon: typeof Mail
  label: string
  value?: string | null
  href?: string
  actionLabel?: string
}) {
  if (!value) return null
  return (
    <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between sm:gap-6">
      <div className="flex gap-4">
        <span className="mt-1 grid size-10 shrink-0 place-items-center rounded-full border border-neutral-200 bg-white">
          <Icon size={17} strokeWidth={1.75} />
        </span>
        <div>
          <p className="text-sm text-neutral-500">{label}</p>
          {href ? (
            <a
              className="mt-1 block text-xl font-medium tracking-tight text-neutral-950 underline-offset-4 hover:underline sm:text-2xl"
              href={href}
            >
              {value}
            </a>
          ) : (
            <p className="mt-1 text-xl font-medium tracking-tight text-neutral-950 sm:text-2xl">{value}</p>
          )}
        </div>
      </div>
      {href && actionLabel ? (
        <a
          href={href}
          className="inline-flex min-h-11 shrink-0 items-center gap-2 self-start rounded-full border border-neutral-300 px-4 text-sm font-medium text-neutral-900 transition hover:border-neutral-900 sm:mt-1"
        >
          {actionLabel}
          <ArrowUpRight className="size-4" />
        </a>
      ) : null}
    </div>
  )
}

export default ContactPage
