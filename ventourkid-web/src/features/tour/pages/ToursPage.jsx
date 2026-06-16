import AddIcon from '@mui/icons-material/Add'

import AppButton from '../../../shared/components/AppButton'
import AppDataGrid from '../../../shared/components/AppDataGrid'
import AppPageHeader from '../../../shared/components/AppPageHeader'

const rows = [
  { id: 1, name: 'Museum Discovery', status: 'Planning', guide: 'Unassigned' },
  { id: 2, name: 'Botanical Garden', status: 'Ready', guide: 'Nguyen Van A' },
]

const columns = [
  { field: 'name', headerName: 'Tour', flex: 1, minWidth: 180 },
  { field: 'status', headerName: 'Status', width: 140 },
  { field: 'guide', headerName: 'Guide', flex: 1, minWidth: 180 },
]

function ToursPage() {
  return (
    <>
      <AppPageHeader
        title="Tours"
        description="Manage tour programs and operational readiness."
        action={
          <AppButton startIcon={<AddIcon />}>
            New tour
          </AppButton>
        }
      />
      <AppDataGrid rows={rows} columns={columns} />
    </>
  )
}

export default ToursPage
