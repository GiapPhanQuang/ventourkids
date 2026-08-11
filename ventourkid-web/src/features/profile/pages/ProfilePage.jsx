import { useEffect, useState } from 'react'
import { Box, CircularProgress, Stack } from '@mui/material'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import { getOwnProfile } from '../../auth/api/authApi'
import { useAuthStore } from '../../auth/store/authStore'
import { USER_ROLES, getUserRole } from '../../auth/accessControl'
import ParentProfileView from '../components/parent/ParentProfileView'
import ProfileEditForm from '../components/ProfileEditForm'

function ProfilePage() {
  const user = useAuthStore((state) => state.user)
  const [profile, setProfile] = useState(null)
  const [loading, setLoading] = useState(true)

  const userRole = getUserRole(user)
  const isParent = userRole === USER_ROLES.PARENT

  useEffect(() => {
    let cancelled = false
    const timer = setTimeout(() => {
      if (!cancelled) setLoading(true)
    }, 0)

    getOwnProfile()
      .then((data) => {
        if (!cancelled) {
          setProfile(data)
        }
      })
      .catch(() => {
        if (!cancelled) {
          setProfile(null)
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false)
        }
      })

    return () => {
      cancelled = true
      clearTimeout(timer)
    }
  }, [])

  if (loading && !profile && !user) {
    return (
      <Stack sx={{ alignItems: 'center', justifyContent: 'center', py: 8 }}>
        <CircularProgress size={36} />
      </Stack>
    )
  }

  return (
    <Box sx={{ p: { xs: 2, sm: 3, md: 4 } }}>
      {!isParent && (
        <AppPageHeader
          title="Thông tin Tài khoản"
          description="Quản lý hồ sơ định danh và phiên truy cập hệ thống VentourKids."
        />
      )}

      {isParent ? (
        <ParentProfileView
          profile={profile}
          user={user}
          onProfileUpdated={(updated) => setProfile(updated)}
        />
      ) : (
        <ProfileEditForm
          profile={profile}
          user={user}
          onProfileUpdated={(updated) => setProfile(updated)}
        />
      )}
    </Box>
  )
}

export default ProfilePage
