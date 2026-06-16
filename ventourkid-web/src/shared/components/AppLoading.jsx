import { Box, CircularProgress } from '@mui/material'

function AppLoading() {
  return (
    <Box sx={{ display: 'grid', minHeight: 240, placeItems: 'center' }}>
      <CircularProgress />
    </Box>
  )
}

export default AppLoading
