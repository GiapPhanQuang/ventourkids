import { useCallback, useEffect, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Chip,
  FormControl,
  FormControlLabel,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Stack,
  Switch,
  Typography,
} from '@mui/material'
import BugReportOutlinedIcon from '@mui/icons-material/BugReportOutlined'
import PlayArrowOutlinedIcon from '@mui/icons-material/PlayArrowOutlined'
import { toast } from 'sonner'

import {
  getCompletedPlansForDev,
  getDeveloperMode,
  getManualJobs,
  runAllManualJobs,
  runManualJob,
  setDeveloperMode,
} from '../api/adminManagementApi'
import AppLoading from '../../../shared/components/AppLoading'

function formatPlanLabel(plan) {
  const date = plan.plannedDate
    ? new Date(`${plan.plannedDate}T00:00:00`).toLocaleDateString('vi-VN')
    : '—'
  const school = plan.schoolName ? ` · ${plan.schoolName}` : ''
  return `${plan.tourName || 'Tour'} (${date})${school}`
}

function DevToolsPage() {
  const [loading, setLoading] = useState(true)
  const [enabled, setEnabled] = useState(false)
  const [jobs, setJobs] = useState([])
  const [plans, setPlans] = useState([])
  const [selectedPlanId, setSelectedPlanId] = useState('')
  const [busyKey, setBusyKey] = useState('')
  const [lastResults, setLastResults] = useState([])
  const [toggling, setToggling] = useState(false)

  const refresh = useCallback(async () => {
    const [mode, catalog] = await Promise.all([getDeveloperMode(), getManualJobs()])
    const modeOn = Boolean(mode?.enabled)
    setEnabled(modeOn)
    setJobs(catalog?.jobs || [])
    if (modeOn) {
      const completed = await getCompletedPlansForDev()
      setPlans(completed || [])
    } else {
      setPlans([])
      setSelectedPlanId('')
    }
  }, [])

  useEffect(() => {
    refresh()
      .catch((error) => toast.error(error.message || 'Không thể tải công cụ nhà phát triển'))
      .finally(() => setLoading(false))
  }, [refresh])

  const onToggleMode = async (event) => {
    const next = event.target.checked
    setToggling(true)
    try {
      const mode = await setDeveloperMode(next)
      setEnabled(Boolean(mode?.enabled))
      toast.success(next ? 'Đã bật chế độ nhà phát triển' : 'Đã tắt chế độ nhà phát triển')
      await refresh()
    } catch (error) {
      toast.error(error.message || 'Không thể cập nhật chế độ nhà phát triển')
    } finally {
      setToggling(false)
    }
  }

  const onRun = async (jobKey) => {
    setBusyKey(jobKey)
    const planId = selectedPlanId || undefined
    try {
      if (jobKey === 'RUN_ALL') {
        const results = await runAllManualJobs(planId)
        setLastResults(results || [])
        toast.success(planId ? 'Đã chạy tất cả tác vụ cho tour đã chọn' : 'Đã chạy tất cả tác vụ')
      } else {
        const result = await runManualJob(jobKey, planId)
        setLastResults(result ? [result] : [])
        toast.success(result?.message || 'Đã chạy tác vụ')
      }
    } catch (error) {
      toast.error(error.message || 'Không chạy được tác vụ')
    } finally {
      setBusyKey('')
    }
  }

  if (loading) return <AppLoading />

  const actionableJobs = jobs.filter((job) => job.key !== 'RUN_ALL')

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Stack direction="row" spacing={1} alignItems="center">
          <BugReportOutlinedIcon color="warning" />
          <Typography variant="h4" sx={{ fontWeight: 800 }}>Công cụ nhà phát triển</Typography>
        </Stack>
        <Typography color="text.secondary" sx={{ mt: 0.5 }}>
          Bật chế độ nhà phát triển, chọn tour đã hoàn thành (tuỳ chọn), rồi chạy tác vụ sau tour.
        </Typography>
      </Box>

      <Alert severity="warning" sx={{ borderRadius: 2 }}>
        Các tác vụ này có thể <strong>xóa hoặc ẩn danh dữ liệu thật</strong>. Chỉ dùng khi kiểm thử.
        {' '}Khi <strong>đã chọn tour</strong>: ép chạy đúng tour đó (không cần chờ cửa sổ lưu trữ).
        {' '}Khi <strong>không chọn</strong>: chạy như cron — chỉ các plan đã đến hạn.
      </Alert>

      <Paper sx={{ p: 2.5, borderRadius: 3 }}>
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} alignItems={{ sm: 'center' }} justifyContent="space-between">
          <Box>
            <Typography fontWeight={700}>Chế độ nhà phát triển</Typography>
            <Typography variant="body2" color="text.secondary">
              Lưu trong chính sách hệ thống <code>DEVELOPER_MODE</code>. Mặc định tắt.
            </Typography>
          </Box>
          <FormControlLabel
            control={
              <Switch
                checked={enabled}
                onChange={onToggleMode}
                disabled={toggling}
                color="warning"
              />
            }
            label={enabled ? 'Đang bật' : 'Đang tắt'}
          />
        </Stack>
      </Paper>

      <Paper sx={{ p: 2.5, borderRadius: 3 }}>
        <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 2 }}>
          <Typography fontWeight={700}>Chạy tác vụ thủ công</Typography>
          <Chip
            size="small"
            label={enabled ? 'Sẵn sàng' : 'Cần bật chế độ nhà phát triển'}
            color={enabled ? 'success' : 'default'}
          />
        </Stack>

        <FormControl fullWidth size="small" sx={{ mb: 2 }} disabled={!enabled}>
          <InputLabel id="completed-plan-label">Tour đã hoàn thành</InputLabel>
          <Select
            labelId="completed-plan-label"
            label="Tour đã hoàn thành"
            value={selectedPlanId}
            onChange={(event) => setSelectedPlanId(event.target.value)}
          >
            <MenuItem value="">
              Không chọn — chạy mọi plan đã đến hạn (như cron)
            </MenuItem>
            {plans.map((plan) => (
              <MenuItem key={plan.operationPlanId} value={plan.operationPlanId}>
                {formatPlanLabel(plan)}
              </MenuItem>
            ))}
          </Select>
        </FormControl>

        {enabled && plans.length === 0 ? (
          <Alert severity="info" sx={{ mb: 2, borderRadius: 2 }}>
            Chưa có kế hoạch ở trạng thái COMPLETED. Hãy complete một tour trước rồi tải lại trang.
          </Alert>
        ) : null}

        {selectedPlanId ? (
          <Alert severity="info" sx={{ mb: 2, borderRadius: 2 }}>
            Đang chọn một tour — các nút bên dưới sẽ <strong>ép xử lý tour này</strong> ngay.
          </Alert>
        ) : null}

        <Stack spacing={1.5}>
          {actionableJobs.map((job) => (
            <Stack
              key={job.key}
              direction={{ xs: 'column', md: 'row' }}
              spacing={1.5}
              alignItems={{ md: 'center' }}
              justifyContent="space-between"
              sx={{
                border: '1px solid',
                borderColor: 'divider',
                borderRadius: 2,
                p: 1.5,
              }}
            >
              <Box>
                <Typography fontWeight={600}>{job.label}</Typography>
                <Typography variant="body2" color="text.secondary">{job.description}</Typography>
              </Box>
              <Button
                variant="contained"
                color="warning"
                startIcon={<PlayArrowOutlinedIcon />}
                disabled={!enabled || Boolean(busyKey)}
                onClick={() => onRun(job.key)}
              >
                {busyKey === job.key ? 'Đang chạy…' : 'Chạy'}
              </Button>
            </Stack>
          ))}

          <Button
            variant="outlined"
            color="warning"
            startIcon={<PlayArrowOutlinedIcon />}
            disabled={!enabled || Boolean(busyKey)}
            onClick={() => onRun('RUN_ALL')}
            sx={{ alignSelf: 'flex-start' }}
          >
            {busyKey === 'RUN_ALL' ? 'Đang chạy tất cả…' : 'Chạy tất cả'}
          </Button>
        </Stack>
      </Paper>

      {lastResults.length > 0 && (
        <Paper sx={{ p: 2.5, borderRadius: 3 }}>
          <Typography fontWeight={700} sx={{ mb: 1 }}>Kết quả gần nhất</Typography>
          <Box
            component="pre"
            sx={{
              m: 0,
              p: 2,
              borderRadius: 2,
              bgcolor: 'grey.100',
              overflow: 'auto',
              fontSize: 13,
            }}
          >
            {JSON.stringify(lastResults, null, 2)}
          </Box>
        </Paper>
      )}
    </Box>
  )
}

export default DevToolsPage
