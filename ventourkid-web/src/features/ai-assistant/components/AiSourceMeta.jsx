import { Chip, Stack, Typography } from '@mui/material'
import InfoOutlinedIcon from '@mui/icons-material/InfoOutlined'
import MenuBookOutlinedIcon from '@mui/icons-material/MenuBookOutlined'

function AiSourceMeta({ grounded, sourceDisclaimer, sources = [] }) {
  if (!sourceDisclaimer && !sources.length) return null

  return (
    <Stack spacing={1.25} sx={{ mt: 1.5 }}>
      {sourceDisclaimer ? (
        <Stack direction="row" spacing={0.75} sx={{ alignItems: 'flex-start' }}>
          <InfoOutlinedIcon color={grounded ? 'primary' : 'warning'} sx={{ fontSize: 18, mt: 0.15 }} />
          <Typography color="text.secondary" variant="caption" sx={{ lineHeight: 1.5 }}>
            {sourceDisclaimer}
          </Typography>
        </Stack>
      ) : null}

      {sources.length ? (
        <Stack spacing={0.75}>
          <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
            <MenuBookOutlinedIcon color="action" sx={{ fontSize: 16 }} />
            <Typography color="text.secondary" variant="caption" sx={{ fontWeight: 600 }}>
              Nguồn tham chiếu
            </Typography>
          </Stack>
          <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 0.75 }}>
            {sources.map((source) => (
              <Chip
                key={`${source.section}-${source.question}`}
                label={source.question}
                size="small"
                title={source.section}
                variant="outlined"
                sx={{ maxWidth: '100%', height: 'auto', '& .MuiChip-label': { whiteSpace: 'normal', py: 0.5 } }}
              />
            ))}
          </Stack>
        </Stack>
      ) : null}
    </Stack>
  )
}

export default AiSourceMeta
