import { Box, Typography } from '@mui/material'

function AppPageHeader({ title, description, action, sx }) {
  return (
    <Box
      sx={{
        display: 'flex',
        alignItems: { xs: 'flex-start', sm: 'center' },
        justifyContent: 'space-between',
        flexDirection: { xs: 'column', sm: 'row' },
        gap: 2,
        mb: 3,
        ...sx,
      }}
    >
      <Box>
        <Typography variant="h5">{title}</Typography>
        {description ? (
          <Typography color="text.secondary" sx={{ mt: 0.5 }}>
            {description}
          </Typography>
        ) : null}
      </Box>
      {action}
    </Box>
  )
}

export default AppPageHeader
