import { useState } from 'react'
import { Box, Chip, Collapse, IconButton, TextField, Tooltip, Typography } from '@mui/material'
import CodeOutlinedIcon from '@mui/icons-material/CodeOutlined'
import ExpandLessOutlinedIcon from '@mui/icons-material/ExpandLessOutlined'
import ExpandMoreOutlinedIcon from '@mui/icons-material/ExpandMoreOutlined'

/**
 * Collapsible textarea for embedding JSON arrays.
 * Shows a compact summary by default; expands to full editor on demand.
 */
function embeddingSummary(rawValue) {
  if (!rawValue?.trim()) return null
  try {
    const arr = JSON.parse(rawValue)
    if (!Array.isArray(arr)) return null
    const preview = arr
      .slice(0, 4)
      .map((n) => (typeof n === 'number' ? n.toFixed(4) : n))
      .join(', ')
    return { length: arr.length, preview: arr.length > 4 ? `[${preview}, …]` : `[${preview}]` }
  } catch {
    return null
  }
}

function EmbeddingField({ label = 'Embedding JSON array', value, onChange }) {
  const [open, setOpen] = useState(false)
  const summary = embeddingSummary(value)

  return (
    <Box>
      {/* Header row */}
      <Box
        sx={{
          display: 'flex',
          alignItems: 'center',
          gap: 1,
          mb: open ? 1 : 0,
          cursor: 'pointer',
          userSelect: 'none',
        }}
        onClick={() => setOpen((v) => !v)}
      >
        <CodeOutlinedIcon color="action" fontSize="small" />
        <Typography variant="body2" color="text.secondary" sx={{ flex: 1 }}>
          {label}
        </Typography>

        {summary ? (
          <Chip
            label={`${summary.length} dims · ${summary.preview}`}
            size="small"
            variant="outlined"
            color="default"
            sx={{ maxWidth: 260, fontFamily: 'monospace', fontSize: 11 }}
          />
        ) : (
          <Chip label="empty" size="small" variant="outlined" color="warning" />
        )}

        <Tooltip title={open ? 'Collapse' : 'Expand to edit'}>
          <IconButton size="small">
            {open ? <ExpandLessOutlinedIcon fontSize="small" /> : <ExpandMoreOutlinedIcon fontSize="small" />}
          </IconButton>
        </Tooltip>
      </Box>

      {/* Expandable editor */}
      <Collapse in={open} unmountOnExit>
        <TextField
          fullWidth
          label={label}
          minRows={4}
          multiline
          size="small"
          value={value}
          onChange={onChange}
          slotProps={{
            input: { sx: { fontFamily: 'monospace', fontSize: 12 } },
          }}
        />
      </Collapse>
    </Box>
  )
}

export default EmbeddingField
