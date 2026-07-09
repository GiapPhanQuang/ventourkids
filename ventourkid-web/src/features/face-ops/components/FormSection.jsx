import { Paper, Stack, Typography } from '@mui/material'

function FormSection({ title, children, action }) {
  return (
    <Paper
      variant="outlined"
      sx={{ borderColor: 'divider', borderRadius: 1, p: { xs: 2, md: 2.5 } }}
    >
      <Stack spacing={2}>
        <Stack
          alignItems={{ xs: 'stretch', sm: 'center' }}
          direction={{ xs: 'column', sm: 'row' }}
          justifyContent="space-between"
          spacing={1.5}
        >
          <Typography fontWeight={800} variant="subtitle1">{title}</Typography>
          {action}
        </Stack>
        {children}
      </Stack>
    </Paper>
  )
}

export default FormSection
