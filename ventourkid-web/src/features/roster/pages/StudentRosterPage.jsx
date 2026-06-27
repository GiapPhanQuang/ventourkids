import { useState } from 'react'
import { Box, Button, Stack } from '@mui/material'
import UploadFileIcon from '@mui/icons-material/UploadFile'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import AppEmptyView from '../../../shared/components/AppEmptyView'
import RosterImportModal from '../components/RosterImportModal'

function StudentRosterPage() {
  const [importModalOpen, setImportModalOpen] = useState(false)

  return (
    <Stack spacing={3}>
      <AppPageHeader
        title="Danh sách học sinh"
        description="Quản lý danh sách học sinh và trạng thái liên kết phụ huynh cho các tour."
        action={
          <Button
            variant="contained"
            startIcon={<UploadFileIcon />}
            onClick={() => setImportModalOpen(true)}
          >
            Import Roster
          </Button>
        }
      />

      <Box>
        <AppEmptyView
          title="Chưa có dữ liệu học sinh"
          description="Vui lòng import danh sách học sinh từ file Excel/CSV để bắt đầu."
        />
      </Box>

      <RosterImportModal
        open={importModalOpen}
        onClose={() => setImportModalOpen(false)}
        bookingId="64c151e2-ebe8-4325-b11d-db54b3a87926" // A mock/test booking UUID for MVP
      />
    </Stack>
  )
}

export default StudentRosterPage
