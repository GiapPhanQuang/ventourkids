import { Paper, Stack, Typography } from '@mui/material'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import { useAuthStore } from '../../auth/store/authStore'

function ProfilePage() {
  const user = useAuthStore((state) => state.user)

  return (
    <>
      <AppPageHeader title="Profile" description="Current signed-in account." />
      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', p: 3 }}>
        <Stack spacing={1}>
          <Typography variant="h6">{user?.name || 'VentourKid User'}</Typography>
          <Typography color="text.secondary">{user?.email || 'No email loaded'}</Typography>
        </Stack>
      </Paper>
    </>
  )
}

export default ProfilePage
