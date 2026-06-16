import { zodResolver } from '@hookform/resolvers/zod'
import { Box, Container, Paper, Stack, Typography } from '@mui/material'
import { useForm } from 'react-hook-form'
import { useLocation, useNavigate } from 'react-router-dom'
import { toast } from 'sonner'
import { z } from 'zod'

import AppButton from '../../../shared/components/AppButton'
import AppTextField from '../../../shared/components/AppTextField'
import { useAuthStore } from '../store/authStore'

const loginSchema = z.object({
  email: z.string().email('Enter a valid email address.'),
  password: z.string().min(6, 'Password must be at least 6 characters.'),
})

function LoginPage() {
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
      email: '',
      password: '',
    },
  })

  const onSubmit = (values) => {
    setSession({
      accessToken: 'development-access-token',
      refreshToken: 'development-refresh-token',
      user: {
        email: values.email,
        name: 'VentourKid User',
      },
    })
    toast.success('Signed in for local development.')
    navigate(location.state?.from?.pathname || '/dashboard', { replace: true })
  }

  return (
    <Box
      sx={{
        bgcolor: 'background.default',
        display: 'grid',
        minHeight: '100vh',
        placeItems: 'center',
        px: 2,
      }}
    >
      <Container maxWidth="xs">
        <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', p: 4 }}>
          <Stack spacing={3}>
            <Box>
              <Typography variant="h4">VentourKid</Typography>
              <Typography color="text.secondary" sx={{ mt: 1 }}>
                Sign in to continue.
              </Typography>
            </Box>
            <Stack component="form" spacing={2} onSubmit={handleSubmit(onSubmit)}>
              <AppTextField
                label="Email"
                type="email"
                error={Boolean(errors.email)}
                helperText={errors.email?.message}
                {...register('email')}
              />
              <AppTextField
                label="Password"
                type="password"
                error={Boolean(errors.password)}
                helperText={errors.password?.message}
                {...register('password')}
              />
              <AppButton fullWidth size="large" type="submit" disabled={isSubmitting}>
                Sign in
              </AppButton>
            </Stack>
          </Stack>
        </Paper>
      </Container>
    </Box>
  )
}

export default LoginPage
