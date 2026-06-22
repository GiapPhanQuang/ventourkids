import { getSupabaseClient } from '../../../core/supabase/supabaseClient'

const AUTH_RETURN_TO_KEY = 'ventourkid.auth.returnTo'
const SIGNUP_PROFILE_KEY = 'ventourkid.auth.signupProfile'

function getOAuthRedirectUrl() {
  return `${window.location.origin}/auth/callback`
}

function cleanAuthCallbackUrl() {
  const url = new URL(window.location.href)
  const callbackParams = ['code', 'state', 'error', 'error_code', 'error_description']

  callbackParams.forEach((param) => {
    url.searchParams.delete(param)
  })

  url.hash = ''
  window.history.replaceState(window.history.state, '', `${url.pathname}${url.search}${url.hash}`)
}

function getAuthCallbackParams() {
  const params = new URLSearchParams(window.location.search)
  const hash = window.location.hash.startsWith('#') ? window.location.hash.slice(1) : window.location.hash
  const hashParams = new URLSearchParams(hash)

  hashParams.forEach((value, key) => {
    if (!params.has(key)) {
      params.set(key, value)
    }
  })

  return params
}

function normalizeIdentifier(identifier) {
  const value = identifier.trim()
  return value.includes('@') ? { email: value } : { phone: value }
}

function normalizeReturnTo(returnTo) {
  if (!returnTo || !returnTo.startsWith('/') || returnTo.startsWith('//')) {
    return '/dashboard'
  }

  return returnTo
}

function getStoredSignupProfile() {
  const value = window.localStorage.getItem(SIGNUP_PROFILE_KEY)
  if (!value) {
    return null
  }

  try {
    return JSON.parse(value)
  } catch {
    window.localStorage.removeItem(SIGNUP_PROFILE_KEY)
    return null
  }
}

export function userFromSupabaseSession(session) {
  const user = session?.user
  if (!user) {
    return null
  }

  const metadata = user.user_metadata || {}

  return {
    id: user.id,
    email: user.email || metadata.email || null,
    phoneNumber: user.phone || metadata.phoneNumber || metadata.phone_number || null,
    role: metadata.role || 'PARENT',
    name: metadata.fullName || metadata.full_name || metadata.name || user.email || user.phone || 'VentourKids User',
    avatarUrl: metadata.avatar_url || metadata.picture || null,
    provider: user.app_metadata?.provider || null,
  }
}

export async function signInWithSupabasePassword({ identifier, password }) {
  const supabase = getSupabaseClient()
  const credentials = normalizeIdentifier(identifier)
  const { data, error } = await supabase.auth.signInWithPassword({
    ...credentials,
    password,
  })

  if (error) {
    throw error
  }

  const user = userFromSupabaseSession(data.session)
  if (!user) {
    throw new Error('Invalid Supabase login response.')
  }

  return { user }
}

export async function signUpWithSupabasePassword({
  fullName,
  phoneNumber,
  email,
  password,
  role,
  termsAccepted,
  termsAcceptedAt,
  termsVersion,
}) {
  const supabase = getSupabaseClient()
  const { data, error } = await supabase.auth.signUp({
    email: email.trim(),
    password,
    options: {
      data: {
        fullName: fullName.trim(),
        phoneNumber: phoneNumber.trim(),
        role,
        termsAccepted: Boolean(termsAccepted),
        termsAcceptedAt,
        termsVersion,
      },
      emailRedirectTo: getOAuthRedirectUrl(),
    },
  })

  if (error) {
    throw error
  }

  return { user: userFromSupabaseSession(data.session), needsConfirmation: !data.session }
}

export async function signInWithSupabaseOAuth(provider, { returnTo = '/dashboard', signupProfile } = {}) {
  const supabase = getSupabaseClient()

  window.localStorage.setItem(AUTH_RETURN_TO_KEY, normalizeReturnTo(returnTo))
  if (signupProfile) {
    window.localStorage.setItem(SIGNUP_PROFILE_KEY, JSON.stringify(signupProfile))
  } else {
    window.localStorage.removeItem(SIGNUP_PROFILE_KEY)
  }

  const providerOptions = {
    redirectTo: getOAuthRedirectUrl(),
    skipBrowserRedirect: true,
  }

  if (provider === 'google') {
    providerOptions.queryParams = {
      prompt: 'select_account',
    }
  }

  const { data, error } = await supabase.auth.signInWithOAuth({
    provider,
    options: providerOptions,
  })

  if (error) {
    throw error
  }

  if (!data?.url) {
    throw new Error(`Unable to start ${provider} sign-in. Check that the provider is enabled in Supabase.`)
  }

  window.location.assign(data.url)
}

export async function completeSupabaseAuthCallback() {
  const supabase = getSupabaseClient()
  const params = getAuthCallbackParams()
  const providerError = params.get('error_description') || params.get('error')

  if (providerError) {
    throw new Error(providerError)
  }

  const { data, error } = await supabase.auth.getSession()
  if (error) {
    throw error
  }

  let session = data.session
  const signupProfile = getStoredSignupProfile()

  if (session?.user && signupProfile) {
    const { data: updatedData, error: updateError } = await supabase.auth.updateUser({
      data: {
        fullName: signupProfile.fullName?.trim() || session.user.user_metadata?.fullName,
        phoneNumber: signupProfile.phoneNumber?.trim() || session.user.user_metadata?.phoneNumber,
        role: signupProfile.role,
        termsAccepted: Boolean(signupProfile.termsAccepted),
        termsAcceptedAt: signupProfile.termsAcceptedAt,
        termsVersion: signupProfile.termsVersion,
      },
    })

    if (updateError) {
      throw updateError
    }

    session = {
      ...session,
      user: updatedData.user || session.user,
    }
  }

  window.localStorage.removeItem(SIGNUP_PROFILE_KEY)
  const returnTo = normalizeReturnTo(window.localStorage.getItem(AUTH_RETURN_TO_KEY) || '/dashboard')
  window.localStorage.removeItem(AUTH_RETURN_TO_KEY)

  const user = userFromSupabaseSession(session)
  if (!user) {
    cleanAuthCallbackUrl()
    throw new Error('No Supabase session found after authentication. Please start sign-in again from this browser tab.')
  }

  return { user, returnTo }
}

export async function getCurrentSupabaseUser() {
  const supabase = getSupabaseClient()
  const { data, error } = await supabase.auth.getSession()

  if (error) {
    throw error
  }

  return userFromSupabaseSession(data.session)
}

export function subscribeToSupabaseAuth(callback) {
  const supabase = getSupabaseClient()
  const { data } = supabase.auth.onAuthStateChange((_event, session) => {
    callback(userFromSupabaseSession(session))
  })

  return () => data.subscription.unsubscribe()
}

export async function signOutSupabase() {
  const supabase = getSupabaseClient()
  const { error } = await supabase.auth.signOut()

  if (error) {
    throw error
  }
}
