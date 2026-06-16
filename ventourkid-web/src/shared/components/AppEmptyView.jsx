import { Box, Typography } from '@mui/material'
import InboxOutlinedIcon from '@mui/icons-material/InboxOutlined'

function AppEmptyView({ title = 'No data yet', description = 'Records will appear here.' }) {
  return (
    <Box
      sx={{
        border: '1px dashed',
        borderColor: 'divider',
        borderRadius: 2,
        display: 'grid',
        minHeight: 220,
        placeItems: 'center',
        px: 2,
        textAlign: 'center',
      }}
    >
      <Box>
        <InboxOutlinedIcon color="disabled" sx={{ fontSize: 44, mb: 1 }} />
        <Typography variant="h6">{title}</Typography>
        <Typography color="text.secondary" sx={{ mt: 0.5 }}>
          {description}
        </Typography>
      </Box>
    </Box>
  )
}

export default AppEmptyView
