import { Box, Container } from '@mui/material'

import AiAssistantPublicHeader from '../components/AiAssistantPublicHeader'
import AiAssistantPage from './AiAssistantPage'

function AiAssistantPublicPage() {
  return (
    <Box sx={{ bgcolor: '#F7FAFC', minHeight: '100vh' }}>
      <AiAssistantPublicHeader />
      <Container maxWidth="md" sx={{ py: { xs: 2, md: 3 } }}>
        <AiAssistantPage showPageHeader={false} />
      </Container>
    </Box>
  )
}

export default AiAssistantPublicPage
