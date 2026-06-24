import { Paper, Stack, Typography } from '@mui/material'
import { useEffect, useState } from 'react'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import { getOwnProfile } from '../../auth/api/authApi'
import { useAuthStore } from '../../auth/store/authStore'

function ProfilePage() {
  const user = useAuthStore((state) => state.user)
  const [profile, setProfile] = useState(null)

  useEffect(() => {
    let cancelled = false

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

    return () => {
      cancelled = true
    }
  }, [])

  return (
    <>
      <AppPageHeader title="Profile" description="Current signed-in account." />
      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', p: 3 }}>
        <Stack spacing={1}>
          <Typography variant="h6">{profile?.fullName || user?.name || 'VentourKid User'}</Typography>
          <Typography color="text.secondary">{profile?.email || user?.email || 'No email loaded'}</Typography>
          <Typography color="text.secondary">{profile?.phoneNumber || user?.phoneNumber || 'No phone loaded'}</Typography>
          <Typography color="text.secondary">{profile?.role || profile?.roles?.[0] || user?.role || 'No role loaded'}</Typography>
        </Stack>
      </Paper>
    </>
  )
}

export default ProfilePage
