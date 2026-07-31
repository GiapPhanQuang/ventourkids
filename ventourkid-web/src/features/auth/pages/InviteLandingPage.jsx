import { useEffect, useMemo, useState } from 'react'
import { Check, Compass, Copy, Download, ExternalLink, Smartphone } from 'lucide-react'
import { motion } from 'motion/react'
import { Link as RouterLink, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import { getPublicAppDistribution } from '../../../management/admin/api/adminManagementApi'

const heroVideo = '/videos/home-banner.mp4'

const fadeUp = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0, transition: { duration: 0.55, ease: 'easeOut' } },
}

/**
 * Public fallback for SMS invitation links.
 *
 * Distribution model: sideloaded APK (not Play Store / App Store).
 * Flow: SMS HTTPS → this landing → try custom scheme ventourkids://invite/{token}
 *       + CTA tải APK nếu chưa cài app.
 */
function InviteLandingPage() {
  const { token } = useParams()
  const [copied, setCopied] = useState(false)
  const [apkUrl, setApkUrl] = useState('')
  const [apkLoading, setApkLoading] = useState(true)

  const inviteUrl = useMemo(() => {
    if (typeof window === 'undefined') return ''
    return `${window.location.origin}/invite/${token || ''}`
  }, [token])

  const appDeepLink = useMemo(
    () => (token ? `ventourkids://invite/${token}` : ''),
    [token],
  )

  useEffect(() => {
    getPublicAppDistribution()
      .then((config) => setApkUrl(config?.apkDownloadUrl || ''))
      .catch(() => setApkUrl(''))
      .finally(() => setApkLoading(false))
  }, [])

  useEffect(() => {
    if (!token || !appDeepLink) return
    const ua = navigator.userAgent || ''
    const isAndroid = /Android/i.test(ua)
    if (!isAndroid) return

    // Best-effort open sideloaded app via custom scheme.
    const timer = window.setTimeout(() => {
      window.location.href = appDeepLink
    }, 500)
    return () => window.clearTimeout(timer)
  }, [appDeepLink, token])

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(inviteUrl)
      setCopied(true)
      toast.success('Đã sao chép liên kết kích hoạt.')
      window.setTimeout(() => setCopied(false), 2000)
    } catch {
      toast.error('Không thể sao chép. Hãy chọn và copy thủ công.')
    }
  }

  const handleOpenApp = () => {
    if (!appDeepLink) return
    window.location.href = appDeepLink
  }

  if (!token) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-neutral-950 px-4 text-white">
        <div className="max-w-md text-center">
          <h1 className="text-2xl font-bold">Liên kết không hợp lệ</h1>
          <p className="mt-2 text-neutral-300">Vui lòng mở đúng link trong tin nhắn SMS từ nhà trường.</p>
          <RouterLink to="/login" className="mt-6 inline-flex text-sm font-semibold underline">
            Về trang đăng nhập
          </RouterLink>
        </div>
      </div>
    )
  }

  return (
    <div className="relative min-h-screen overflow-hidden bg-neutral-950 text-white">
      <motion.video
        className="absolute inset-0 h-full w-full object-cover opacity-40"
        autoPlay
        muted
        loop
        playsInline
        src={heroVideo}
        initial="hidden"
        animate="show"
        variants={{
          hidden: { opacity: 0, scale: 1.04 },
          show: { opacity: 0.4, scale: 1, transition: { duration: 1.1 } },
        }}
      />
      <div className="absolute inset-0 bg-gradient-to-b from-black/70 via-black/55 to-black/85" />

      <div className="relative z-10 mx-auto flex min-h-screen max-w-lg flex-col justify-center px-5 py-12">
        <motion.div initial="hidden" animate="show" variants={fadeUp} className="mb-8 flex items-center gap-3">
          <div className="flex h-11 w-11 items-center justify-center rounded-2xl bg-white/10 backdrop-blur">
            <Compass className="h-5 w-5" />
          </div>
          <div>
            <p className="text-xs font-semibold uppercase tracking-[0.2em] text-white/70">VentourKids</p>
            <p className="text-sm text-white/80">Kích hoạt tài khoản</p>
          </div>
        </motion.div>

        <motion.div
          initial="hidden"
          animate="show"
          variants={fadeUp}
          className="rounded-3xl border border-white/10 bg-white/10 p-6 shadow-2xl backdrop-blur-md"
        >
          <div className="mb-4 flex h-12 w-12 items-center justify-center rounded-2xl bg-emerald-500/20 text-emerald-300">
            <Smartphone className="h-6 w-6" />
          </div>
          <h1 className="text-2xl font-bold tracking-tight">Mở app trên điện thoại</h1>
          <p className="mt-3 text-sm leading-relaxed text-white/75">
            Ứng dụng VentourKids được cài từ file APK (không qua CH Play / App Store).
            Cần mở app trên Android để đặt mật khẩu và kích hoạt tài khoản.
          </p>

          <ol className="mt-5 space-y-2 text-sm text-white/80">
            <li>1. Tải và cài APK VentourKids (bật “Cài từ nguồn không xác định” nếu hệ thống yêu cầu)</li>
            <li>2. Quay lại trang này và bấm <b>Mở ứng dụng</b></li>
            <li>3. Đặt mật khẩu mới trong app</li>
          </ol>

          <div className="mt-6 rounded-2xl border border-white/10 bg-black/30 p-3">
            <p className="mb-2 text-xs font-medium uppercase tracking-wide text-white/50">Liên kết kích hoạt</p>
            <p className="break-all font-mono text-xs text-white/90">{inviteUrl}</p>
          </div>

          <div className="mt-4 flex flex-col gap-2">
            <button
              type="button"
              onClick={handleOpenApp}
              className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-white px-4 py-3 text-sm font-semibold text-neutral-950 transition hover:bg-white/90"
            >
              <ExternalLink className="h-4 w-4" />
              Mở ứng dụng
            </button>
            {apkUrl ? (
              <a
                href={apkUrl}
                className="inline-flex w-full items-center justify-center gap-2 rounded-xl border border-emerald-400/40 bg-emerald-500/15 px-4 py-3 text-sm font-semibold text-emerald-100 transition hover:bg-emerald-500/25"
              >
                <Download className="h-4 w-4" />
                Tải APK VentourKids
              </a>
            ) : !apkLoading ? (
              <p className="rounded-xl border border-amber-400/30 bg-amber-500/10 px-3 py-2 text-xs text-amber-100">
                Chưa cấu hình link tải APK. Liên hệ nhà trường / vận hành để nhận file cài đặt.
              </p>
            ) : null}
            <button
              type="button"
              onClick={handleCopy}
              className="inline-flex w-full items-center justify-center gap-2 rounded-xl border border-white/20 px-4 py-3 text-sm font-semibold text-white transition hover:bg-white/10"
            >
              {copied ? <Check className="h-4 w-4" /> : <Copy className="h-4 w-4" />}
              {copied ? 'Đã sao chép' : 'Sao chép link web'}
            </button>
          </div>
        </motion.div>

        <motion.p initial="hidden" animate="show" variants={fadeUp} className="mt-6 text-center text-sm text-white/60">
          Đã có tài khoản?{' '}
          <RouterLink to="/login" className="font-semibold text-white underline underline-offset-4">
            Đăng nhập web
          </RouterLink>
        </motion.p>
      </div>
    </div>
  )
}

export default InviteLandingPage
