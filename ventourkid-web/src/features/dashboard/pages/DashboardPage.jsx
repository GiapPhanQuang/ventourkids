import { Grid, Paper, Typography } from '@mui/material'
import dayjs from 'dayjs'

import AppPageHeader from '../../../shared/components/AppPageHeader'

const metrics = [
  { label: 'Active tours', value: '12' },
  { label: 'Children on trip', value: '328' },
  { label: 'Open incidents', value: '3' },
  { label: 'Pending approvals', value: '18' },
]

function DashboardPage() {
  return (
    <>
      <AppPageHeader
        title="Dashboard"
        description={`Overview for ${dayjs().format('DD MMM YYYY')}`}
      />
      <Grid container spacing={2}>
        {metrics.map((metric) => (
          <Grid key={metric.label} size={{ xs: 12, sm: 6, md: 3 }}>
            <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', p: 2.5 }}>
              <Typography color="text.secondary">{metric.label}</Typography>
              <Typography variant="h4" sx={{ mt: 1 }}>
                {metric.value}
              </Typography>
            </Paper>
          </Grid>
        ))}
      </Grid>
    </>
  )
}

export default DashboardPage
