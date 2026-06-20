import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import {
  Apple,
  ArrowLeft,
  ArrowRight,
  ChevronRight,
  Eye,
  EyeOff,
  Heart,
  X,
} from 'lucide-react'
import { motion } from 'motion/react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link as RouterLink, useLocation, useNavigate } from 'react-router-dom'
import { toast } from 'sonner'
import { z } from 'zod'

import { useAuthStore } from '../store/authStore'

const loginSchema = z.object({
  username: z.string().min(2, 'Enter your username.'),
  password: z.string().min(6, 'Password must be at least 6 characters.'),
  remember: z.boolean().optional(),
})

const heroImage =
  'https://images.unsplash.com/photo-1506905925346-21bda4d32df4?auto=format&fit=crop&w=1400&q=90'

const socialProviders = [
  { label: 'Continue with Apple', icon: Apple },
  { label: 'Continue with Google', icon: null, text: 'G', className: 'text-[#4285f4]' },
  { label: 'Continue with X', icon: X },
]

function LoginPage() {
  const [showPassword, setShowPassword] = useState(false)
  const navigate = useNavigate()
  const location = useLocation()
  const setSession = useAuthStore((state) => state.setSession)
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(loginSchema),
    defaultValues: {
      username: 'eli_trekker',
      password: 'password',
      remember: true,
    },
  })

  const onSubmit = (values) => {
    setSession({
      accessToken: 'development-access-token',
      refreshToken: values.remember ? 'development-refresh-token' : undefined,
      user: {
        email: `${values.username}@ventourkids.local`,
        name: values.username,
      },
    })
    toast.success('Signed in for local development.')
    navigate(location.state?.from?.pathname || '/dashboard', { replace: true })
  }

  return (
    <main className="min-h-screen overflow-hidden bg-white font-sans text-black">
      <div className="grid min-h-screen lg:grid-cols-[51.8%_48.2%]">
        <motion.section
          className="flex min-h-screen items-center justify-center px-6 py-10"
          initial={{ opacity: 0, x: -24 }}
          animate={{ opacity: 1, x: 0 }}
          transition={{ duration: 0.65, ease: 'easeOut' }}
        >
          <div className="w-full max-w-[352px]">
            <div className="text-center">
              <h1 className="font-serif text-[34px] font-normal leading-none tracking-[-0.02em]">
                VentourKids
              </h1>
              <p className="mt-3 text-[13px] tracking-[0.28em] text-neutral-700">
                Explore More. Experience Life.
              </p>
            </div>

            <div className="mt-8 grid grid-cols-2 gap-2">
              <motion.button
                className="h-11 rounded-md border border-black text-sm font-medium"
                type="button"
                whileHover={{ scale: 1.02 }}
                whileTap={{ scale: 0.98 }}
              >
                Sign Up
              </motion.button>
              <motion.button
                className="h-11 rounded-md bg-black text-sm font-medium text-white"
                type="button"
                whileHover={{ scale: 1.02 }}
                whileTap={{ scale: 0.98 }}
              >
                Log In
              </motion.button>
            </div>

            <form className="mt-12" onSubmit={handleSubmit(onSubmit)}>
              <div>
                <h2 className="text-[31px] font-semibold leading-tight">Journey Begins</h2>
                <p className="mt-4 text-[13px] text-neutral-700">Log In with Open account</p>
              </div>

              <div className="mt-3 grid grid-cols-3 gap-3">
                {socialProviders.map((provider) => {
                  const Icon = provider.icon

                  return (
                    <motion.button
                      aria-label={provider.label}
                      className="grid h-11 place-items-center rounded-md border border-cyan-200 text-[25px] font-semibold"
                      key={provider.label}
                      type="button"
                      whileHover={{ y: -3 }}
                      whileTap={{ scale: 0.98 }}
                    >
                      {Icon ? <Icon size={24} fill={provider.icon === Apple ? 'currentColor' : 'none'} /> : (
                        <span className={provider.className}>{provider.text}</span>
                      )}
                    </motion.button>
                  )
                })}
              </div>

              <div className="my-7 flex items-center gap-4">
                <span className="h-px flex-1 bg-cyan-100" />
                <span className="text-sm font-medium">or</span>
                <span className="h-px flex-1 bg-cyan-100" />
              </div>

              <div className="space-y-5">
                <div>
                  <label className="relative block">
                    <span className="absolute -top-2.5 left-4 bg-white px-2 text-xs text-neutral-500">
                      Username
                    </span>
                    <input
                      className="h-[56px] w-full rounded-md border border-cyan-200 bg-white px-5 text-[15px] font-semibold outline-none transition focus:border-cyan-300 focus:ring-4 focus:ring-cyan-50"
                      {...register('username')}
                    />
                  </label>
                  {errors.username && (
                    <p className="mt-1 text-xs text-red-500">{errors.username.message}</p>
                  )}
                </div>

                <div>
                  <label className="relative block">
                    <span className="absolute -top-2.5 left-4 bg-white px-2 text-xs text-neutral-500">
                      Password
                    </span>
                    <input
                      className="h-[56px] w-full rounded-md border border-cyan-200 bg-white px-5 pr-12 text-[15px] font-semibold outline-none transition focus:border-cyan-300 focus:ring-4 focus:ring-cyan-50"
                      type={showPassword ? 'text' : 'password'}
                      {...register('password')}
                    />
                    <button
                      aria-label={showPassword ? 'Hide password' : 'Show password'}
                      className="absolute right-4 top-1/2 -translate-y-1/2"
                      onClick={() => setShowPassword((value) => !value)}
                      type="button"
                    >
                      {showPassword ? <EyeOff size={19} /> : <Eye size={19} />}
                    </button>
                  </label>
                  {errors.password && (
                    <p className="mt-1 text-xs text-red-500">{errors.password.message}</p>
                  )}
                </div>
              </div>

              <div className="mt-3 flex items-center justify-between text-xs text-neutral-600">
                <label className="flex items-center gap-2">
                  <input
                    className="size-3 accent-black"
                    type="checkbox"
                    {...register('remember')}
                  />
                  Remember me
                </label>
                <a className="font-medium text-black" href="/login">
                  Forgot Password?
                </a>
              </div>

              <motion.button
                className="mt-8 h-[56px] w-full rounded-md bg-black text-lg font-semibold text-white disabled:cursor-not-allowed disabled:opacity-70"
                disabled={isSubmitting}
                type="submit"
                whileHover={{ scale: 1.02 }}
                whileTap={{ scale: 0.98 }}
              >
                Log In
              </motion.button>
            </form>
          </div>
        </motion.section>

        <motion.section
          className="relative hidden min-h-screen overflow-hidden bg-white lg:block"
          initial={{ opacity: 0, x: 24 }}
          animate={{ opacity: 1, x: 0 }}
          transition={{ duration: 0.65, ease: 'easeOut', delay: 0.08 }}
        >
          <div
            className="absolute inset-0 overflow-hidden"
            style={{
              clipPath:
                'polygon(21% 0, 100% 0, 100% 96%, 94% 96%, 92% 100%, 0 100%, 0 8%, 8% 8%, 10% 4%, 19% 4%)',
            }}
          >
            <img
              alt="Mountain lake travel destination"
              className="size-full object-cover"
              src={heroImage}
            />
            <div className="absolute inset-0 bg-gradient-to-b from-black/5 via-black/0 to-black/45" />
          </div>

          <motion.article
            className="absolute right-[9%] top-[7%] w-[195px] rounded-2xl bg-white/95 p-4 pr-11 shadow-[0_16px_40px_rgba(0,0,0,0.18)] backdrop-blur-md"
            whileHover={{ y: -6 }}
          >
            <button className="absolute -right-3 top-3 grid size-9 place-items-center rounded-full bg-white text-red-500 shadow-md">
              <Heart size={16} fill="currentColor" />
            </button>
            <h3 className="text-[18px] font-semibold leading-tight">Wander, Explore, Experience.</h3>
            <p className="mt-2 text-[9px] leading-4 text-neutral-500">
              Discover new places, embrace adventures, & create unforgettable travel memories worldwide.
            </p>
            <button className="absolute bottom-5 right-3 grid size-6 place-items-center rounded-full bg-white shadow">
              <ChevronRight size={14} />
            </button>
          </motion.article>

          <div className="absolute bottom-[10%] right-[7%] text-right text-white">
            <h2 className="text-[27px] font-medium leading-tight drop-shadow-md">
              Escape the Ordinary,
              <br />
              Embrace the Journey!
            </h2>
            <div className="mt-3 rounded-full border border-white/70 bg-white/20 px-10 py-1.5 text-[11px] backdrop-blur-sm">
              Experience the world your way!
            </div>
          </div>

          <div className="absolute bottom-[8%] left-[9%] flex gap-5">
            <motion.button
              className="grid size-8 place-items-center rounded-full bg-white text-black"
              type="button"
              whileHover={{ scale: 1.08 }}
            >
              <ArrowLeft size={16} />
            </motion.button>
            <motion.button
              className="grid size-8 place-items-center rounded-full bg-white text-black"
              type="button"
              whileHover={{ scale: 1.08 }}
            >
              <ArrowRight size={16} />
            </motion.button>
          </div>
        </motion.section>
      </div>
    </main>
  )
}

export default LoginPage
