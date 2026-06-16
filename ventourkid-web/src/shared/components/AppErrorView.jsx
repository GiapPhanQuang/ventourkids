import { Alert, Box, Button } from '@mui/material'

function AppErrorView({ message = 'Something went wrong.', onRetry }) {
  return (
    <Box sx={{ py: 3 }}>
      <Alert
        severity="error"
        action={
          onRetry ? (
            <Button color="inherit" size="small" onClick={onRetry}>
              Retry
            </Button>
          ) : null
        }
      >
        {message}
      </Alert>
    </Box>
  )
}

export default AppErrorView
