import { createClient } from '@supabase/supabase-js'

import { env } from '../config/env'

let supabaseClient

export function getSupabaseClient() {
  if (!env.supabaseUrl) {
    throw new Error(
      'Missing Supabase URL. Set VITE_SUPABASE_URL in the project root .env.',
    )
  }

  if (!env.supabaseAnonKey) {
    throw new Error(
      'Missing Supabase key. Set VITE_SUPABASE_PUBLISHABLE_KEY in the project root .env.',
    )
  }

  if (!supabaseClient) {
    supabaseClient = createClient(env.supabaseUrl, env.supabaseAnonKey, {
      auth: {
        autoRefreshToken: true,
        detectSessionInUrl: (url) => url.pathname === '/auth/callback',
        flowType: 'implicit',
        persistSession: true,
      },
    })
  }

  return supabaseClient
}
