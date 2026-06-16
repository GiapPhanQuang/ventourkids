import Button from '@mui/material/Button'

function AppButton({ children, ...props }) {
  return (
    <Button variant="contained" disableElevation {...props}>
      {children}
    </Button>
  )
}

export default AppButton
