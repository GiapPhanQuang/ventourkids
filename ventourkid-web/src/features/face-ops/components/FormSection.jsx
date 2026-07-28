import { Paper, Stack, Typography } from '@mui/material'

function FormSection({ title, children, action }) {
  return (
    <Paper
      variant="outlined"
      sx={{ borderColor: 'divider', borderRadius: 1, p: { xs: 2, md: 2.5 } }}
    >
      <Stack spacing={2}>
        <Stack
          direction={{ xs: 'column', sm: 'row' }}
          spacing={1.5}
          sx={{ alignItems: { xs: 'stretch', sm: 'center' }, justifyContent: 'space-between' }}
        >
          <Typography variant="subtitle1" sx={{ fontWeight: 800 }}>{title}</Typography>
          {action}
        </Stack>
        {children}
      </Stack>
    </Paper>
  )
}

export default FormSection
