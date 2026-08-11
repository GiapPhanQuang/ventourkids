import { useEffect, useMemo, useState } from 'react'
import {
  Alert,
  Avatar,
  Box,
  Button,
  Chip,
  CircularProgress,
  Stack,
  Typography,
} from '@mui/material'
import ArrowForwardRoundedIcon from '@mui/icons-material/ArrowForwardRounded'
import CalendarMonthOutlinedIcon from '@mui/icons-material/CalendarMonthOutlined'
import OndemandVideoOutlinedIcon from '@mui/icons-material/OndemandVideoOutlined'
import PersonOutlineOutlinedIcon from '@mui/icons-material/PersonOutlineOutlined'
import PlayCircleFilledWhiteRoundedIcon from '@mui/icons-material/PlayCircleFilledWhiteRounded'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import { useNavigate } from 'react-router-dom'

import {
  getChildTourHistory,
  getChildTours,
  getLinkedChildren,
} from '../../dashboard/api/parentDashboardApi'
import { viewableMediaUrl } from '../../../shared/utils/mediaUrl'

function tourIdOf(tour) {
  return String(tour?.tour_id || tour?.tourId || '').trim()
}

function tourNameOf(tour) {
  return tour?.tour_name || tour?.tourName || tour?.name || 'Tour trải nghiệm'
}

function tourDateOf(tour) {
  return tour?.date || tour?.planned_date || tour?.plannedDate || tour?.completed_at || tour?.completedAt || ''
}

function formatDate(value) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium' }).format(date)
}

function childNameOf(child) {
  return child?.fullName || child?.maskedFullName || child?.displayName || child?.name || 'Học sinh'
}

function tourBucketOf(tour) {
  const raw = String(tour?.tour_bucket || tour?.tourBucket || '').toLowerCase()
  if (raw === 'live' || raw === 'active') return 'live'
  if (raw === 'upcoming') return 'upcoming'
  if (raw === 'past' || raw === 'history' || raw === 'completed') return 'past'
  if (tour?.completed_at || tour?.completedAt) return 'past'
  return 'past'
}

function bucketMeta(bucket) {
  if (bucket === 'live') {
    return { label: 'Đang diễn ra', color: 'error' }
  }
  if (bucket === 'upcoming') {
    return { label: 'Sắp tới', color: 'info' }
  }
  return { label: 'Đã hoàn tất', color: 'success' }
}

/**
 * Parent entry point to pick a tour and open VOD replay history.
 * Route: /parent/vod
 */
export default function ParentVodPickerPage() {
  const navigate = useNavigate()
  const [children, setChildren] = useState([])
  const [selectedChildKey, setSelectedChildKey] = useState('')
  const [tours, setTours] = useState([])
  const [loadingChildren, setLoadingChildren] = useState(true)
  const [loadingTours, setLoadingTours] = useState(false)
  const [error, setError] = useState('')

  const selectedChild = useMemo(
    () => children.find((child) => child.childLinkKey === selectedChildKey) || children[0] || null,
    [children, selectedChildKey],
  )

  useEffect(() => {
    let active = true
    setLoadingChildren(true)
    getLinkedChildren()
      .then((items) => {
        if (!active) return
        const normalized = Array.isArray(items) ? items : []
        setChildren(normalized)
        setSelectedChildKey(normalized[0]?.childLinkKey || '')
      })
      .catch((err) => {
        if (!active) return
        setError(err?.message || 'Không tải được danh sách con.')
      })
      .finally(() => {
        if (active) setLoadingChildren(false)
      })
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    const rosterStudentId = selectedChild?.rosterStudentId
    if (!rosterStudentId) {
      setTours([])
      return undefined
    }

    let active = true
    setLoadingTours(true)
    setError('')
    Promise.all([
      getChildTours(rosterStudentId).catch(() => ({})),
      getChildTourHistory(rosterStudentId).catch(() => []),
    ])
      .then(([toursPayload, historyPayload]) => {
        if (!active) return
        const live = (Array.isArray(toursPayload?.live) ? toursPayload.live : []).map((t) => ({
          ...t,
          tour_bucket: t.tour_bucket || t.tourBucket || 'live',
        }))
        const upcoming = (Array.isArray(toursPayload?.upcoming) ? toursPayload.upcoming : []).map((t) => ({
          ...t,
          tour_bucket: t.tour_bucket || t.tourBucket || 'upcoming',
        }))
        const past = (Array.isArray(toursPayload?.past) ? toursPayload.past : []).map((t) => ({
          ...t,
          tour_bucket: t.tour_bucket || t.tourBucket || 'past',
        }))
        const history = (Array.isArray(historyPayload) ? historyPayload : []).map((t) => ({
          ...t,
          tour_bucket: t.tour_bucket || t.tourBucket || 'past',
        }))
        const merged = [...live, ...upcoming, ...past, ...history]
        const byId = new Map()
        merged.forEach((tour) => {
          const id = tourIdOf(tour)
          if (!id || byId.has(id)) return
          byId.set(id, tour)
        })
        const sorted = [...byId.values()].sort((a, b) => {
          const da = new Date(tourDateOf(a) || 0).getTime()
          const db = new Date(tourDateOf(b) || 0).getTime()
          return db - da
        })
        setTours(sorted)
      })
      .catch((err) => {
        if (!active) return
        setError(err?.message || 'Không tải được danh sách tour.')
        setTours([])
      })
      .finally(() => {
        if (active) setLoadingTours(false)
      })

    return () => {
      active = false
    }
  }, [selectedChild?.rosterStudentId])

  const openVod = (tourId) => {
    if (!tourId) return
    navigate(`/tours/${tourId}/livestream/history`)
  }

  return (
    <Box sx={{ maxWidth: 920, mx: 'auto', pb: 5 }}>
      {/* Hero */}
      <Box
        sx={{
          position: 'relative',
          overflow: 'hidden',
          borderRadius: 4,
          mb: 3,
          px: { xs: 2.5, sm: 3.5 },
          py: { xs: 3, sm: 3.5 },
          color: '#fff',
          background: 'linear-gradient(135deg, #0B4F6C 0%, #1B6CA8 48%, #3BA3C7 100%)',
          boxShadow: '0 18px 40px rgba(11, 79, 108, 0.22)',
        }}
      >
        <Box
          sx={{
            position: 'absolute',
            inset: 0,
            background:
              'radial-gradient(circle at 85% 20%, rgba(255,255,255,0.18), transparent 42%), radial-gradient(circle at 10% 90%, rgba(0,0,0,0.12), transparent 40%)',
            pointerEvents: 'none',
          }}
        />
        <Stack
          direction={{ xs: 'column', sm: 'row' }}
          spacing={2}
          sx={{ position: 'relative', alignItems: { sm: 'center' }, justifyContent: 'space-between' }}
        >
          <Stack direction="row" spacing={2} sx={{ alignItems: 'flex-start' }}>
            <Box
              sx={{
                width: 52,
                height: 52,
                borderRadius: 2.5,
                display: 'grid',
                placeItems: 'center',
                bgcolor: 'rgba(255,255,255,0.16)',
                border: '1px solid rgba(255,255,255,0.22)',
                flexShrink: 0,
              }}
            >
              <OndemandVideoOutlinedIcon sx={{ fontSize: 28 }} />
            </Box>
            <Box>
              <Typography sx={{ fontWeight: 800, fontSize: { xs: 22, sm: 26 }, letterSpacing: '-0.03em', lineHeight: 1.2 }}>
                Xem lại livestream
              </Typography>
              <Typography sx={{ mt: 0.75, opacity: 0.9, maxWidth: 460, fontSize: 14, lineHeight: 1.5 }}>
                Chọn học sinh và tour để mở video ghi hình đã kết thúc.
              </Typography>
            </Box>
          </Stack>
          {!loadingChildren && children.length > 0 ? (
            <Chip
              label={`${tours.length} tour`}
              sx={{
                alignSelf: { xs: 'flex-start', sm: 'center' },
                bgcolor: 'rgba(255,255,255,0.16)',
                color: '#fff',
                fontWeight: 700,
                border: '1px solid rgba(255,255,255,0.22)',
              }}
            />
          ) : null}
        </Stack>
      </Box>

      {error ? (
        <Alert severity="warning" sx={{ mb: 2.5, borderRadius: 3 }}>
          {error}
        </Alert>
      ) : null}

      {loadingChildren ? (
        <Stack sx={{ alignItems: 'center', py: 10 }} spacing={2}>
          <CircularProgress size={34} />
          <Typography color="text.secondary" sx={{ fontWeight: 600 }}>
            Đang tải không gian phụ huynh…
          </Typography>
        </Stack>
      ) : children.length === 0 ? (
        <Box
          sx={{
            py: 8,
            px: 3,
            textAlign: 'center',
            borderRadius: 4,
            border: '1px dashed',
            borderColor: 'divider',
            bgcolor: 'grey.50',
          }}
        >
          <PersonOutlineOutlinedIcon sx={{ fontSize: 48, color: 'grey.400', mb: 1 }} />
          <Typography variant="h6" sx={{ fontWeight: 800, mb: 0.75 }}>
            Chưa liên kết học sinh
          </Typography>
          <Typography color="text.secondary" sx={{ mb: 2.5, maxWidth: 420, mx: 'auto' }}>
            Liên kết con trên Dashboard trước, sau đó quay lại đây để xem lại livestream.
          </Typography>
          <Button variant="contained" onClick={() => navigate('/dashboard')}>
            Về Dashboard
          </Button>
        </Box>
      ) : (
        <>
          {/* Child selector */}
          <Typography variant="overline" sx={{ fontWeight: 800, letterSpacing: 1, color: 'text.secondary' }}>
            Học sinh
          </Typography>
          <Stack
            direction="row"
            spacing={1.25}
            sx={{
              mt: 1,
              mb: 3,
              overflowX: 'auto',
              pb: 0.5,
              mx: { xs: -0.5, sm: 0 },
              px: { xs: 0.5, sm: 0 },
              scrollbarWidth: 'thin',
            }}
          >
            {children.map((child) => {
              const selected = child.childLinkKey === selectedChild?.childLinkKey
              const name = childNameOf(child)
              const avatarUrl = viewableMediaUrl(child.profileImageUrl)
              return (
                <Box
                  key={child.childLinkKey}
                  component="button"
                  type="button"
                  onClick={() => setSelectedChildKey(child.childLinkKey)}
                  sx={{
                    appearance: 'none',
                    border: '2px solid',
                    borderColor: selected ? 'primary.main' : 'divider',
                    bgcolor: selected ? 'rgba(27, 108, 168, 0.06)' : 'background.paper',
                    borderRadius: 999,
                    px: 1.25,
                    py: 0.85,
                    minWidth: 'max-content',
                    cursor: 'pointer',
                    display: 'flex',
                    alignItems: 'center',
                    gap: 1,
                    transition: 'border-color 160ms ease, background-color 160ms ease, transform 160ms ease',
                    '&:hover': {
                      borderColor: selected ? 'primary.main' : 'primary.light',
                      transform: 'translateY(-1px)',
                    },
                  }}
                >
                  <Avatar
                    alt={name}
                    src={avatarUrl || undefined}
                    sx={{
                      width: 32,
                      height: 32,
                      fontSize: 14,
                      fontWeight: 800,
                      bgcolor: selected ? 'primary.main' : 'grey.300',
                    }}
                  >
                    {name.charAt(0)}
                  </Avatar>
                  <Box sx={{ textAlign: 'left', pr: 0.5 }}>
                    <Typography variant="body2" sx={{ fontWeight: 800, lineHeight: 1.2 }}>
                      {name}
                    </Typography>
                    <Typography variant="caption" color="text.secondary" sx={{ display: 'block', lineHeight: 1.2 }}>
                      {child.className || child.grade || 'Học sinh'}
                    </Typography>
                  </Box>
                </Box>
              )
            })}
          </Stack>

          <Stack direction="row" spacing={1} sx={{ alignItems: 'center', justifyContent: 'space-between', mb: 1.5 }}>
            <Typography variant="h6" sx={{ fontWeight: 800 }}>
              Tour của {childNameOf(selectedChild)}
            </Typography>
            {selectedChild?.schoolName ? (
              <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center', color: 'text.secondary' }}>
                <SchoolOutlinedIcon sx={{ fontSize: 16 }} />
                <Typography variant="caption" noWrap sx={{ maxWidth: 220 }}>
                  {selectedChild.schoolName}
                </Typography>
              </Stack>
            ) : null}
          </Stack>

          {loadingTours ? (
            <Stack sx={{ alignItems: 'center', py: 8 }} spacing={1.5}>
              <CircularProgress size={30} />
              <Typography color="text.secondary" variant="body2" sx={{ fontWeight: 600 }}>
                Đang tải danh sách tour…
              </Typography>
            </Stack>
          ) : tours.length === 0 ? (
            <Box
              sx={{
                py: 7,
                px: 3,
                textAlign: 'center',
                borderRadius: 4,
                border: '1px dashed',
                borderColor: 'divider',
                bgcolor: 'grey.50',
              }}
            >
              <OndemandVideoOutlinedIcon sx={{ fontSize: 46, color: 'grey.400', mb: 1 }} />
              <Typography variant="subtitle1" sx={{ fontWeight: 800, mb: 0.5 }}>
                Chưa có tour để xem lại
              </Typography>
              <Typography color="text.secondary" variant="body2">
                Khi học sinh tham gia tour và livestream kết thúc, video ghi hình sẽ hiện tại đây.
              </Typography>
            </Box>
          ) : (
            <Stack spacing={1.5}>
              {tours.map((tour) => {
                const tourId = tourIdOf(tour)
                const dateLabel = formatDate(tourDateOf(tour))
                const bucket = tourBucketOf(tour)
                const meta = bucketMeta(bucket)
                return (
                  <Box
                    key={tourId}
                    component="button"
                    type="button"
                    onClick={() => openVod(tourId)}
                    sx={{
                      appearance: 'none',
                      width: '100%',
                      textAlign: 'left',
                      border: '1px solid',
                      borderColor: 'divider',
                      bgcolor: 'background.paper',
                      borderRadius: 3.5,
                      p: { xs: 1.5, sm: 1.75 },
                      cursor: 'pointer',
                      transition: 'border-color 160ms ease, box-shadow 160ms ease, transform 160ms ease',
                      '&:hover': {
                        borderColor: 'primary.light',
                        boxShadow: '0 10px 28px rgba(15, 23, 42, 0.08)',
                        transform: 'translateY(-1px)',
                        '& .vod-cta': {
                          bgcolor: 'primary.main',
                          color: '#fff',
                          borderColor: 'primary.main',
                        },
                      },
                    }}
                  >
                    <Stack
                      direction="row"
                      spacing={1.75}
                      sx={{ alignItems: 'center' }}
                    >
                      <Box
                        sx={{
                          width: { xs: 64, sm: 76 },
                          height: { xs: 64, sm: 76 },
                          borderRadius: 2.5,
                          flexShrink: 0,
                          display: 'grid',
                          placeItems: 'center',
                          background:
                            'linear-gradient(145deg, #0B4F6C 0%, #3BA3C7 100%)',
                          position: 'relative',
                          overflow: 'hidden',
                        }}
                      >
                        <Box
                          sx={{
                            position: 'absolute',
                            inset: 0,
                            background:
                              'radial-gradient(circle at 30% 30%, rgba(255,255,255,0.25), transparent 55%)',
                          }}
                        />
                        <PlayCircleFilledWhiteRoundedIcon sx={{ color: '#fff', fontSize: 34, position: 'relative' }} />
                      </Box>

                      <Box sx={{ minWidth: 0, flex: 1 }}>
                        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap', mb: 0.5 }}>
                          <Typography
                            variant="subtitle1"
                            noWrap
                            sx={{ fontWeight: 800, maxWidth: { xs: '100%', sm: 420 } }}
                          >
                            {tourNameOf(tour)}
                          </Typography>
                          <Chip
                            label={meta.label}
                            color={meta.color}
                            size="small"
                            sx={{ height: 22, fontWeight: 700, fontSize: 11 }}
                          />
                        </Stack>
                        {dateLabel ? (
                          <Stack direction="row" spacing={0.6} sx={{ alignItems: 'center', color: 'text.secondary' }}>
                            <CalendarMonthOutlinedIcon sx={{ fontSize: 15 }} />
                            <Typography variant="body2">{dateLabel}</Typography>
                          </Stack>
                        ) : (
                          <Typography variant="body2" color="text.secondary">
                            Mở danh sách phiên ghi hình của tour này
                          </Typography>
                        )}
                      </Box>

                      <Button
                        className="vod-cta"
                        size="small"
                        variant="outlined"
                        endIcon={<ArrowForwardRoundedIcon />}
                        onClick={(event) => {
                          event.stopPropagation()
                          openVod(tourId)
                        }}
                        sx={{
                          display: { xs: 'none', sm: 'inline-flex' },
                          fontWeight: 700,
                          borderRadius: 2,
                          flexShrink: 0,
                          transition: 'background-color 160ms ease, color 160ms ease, border-color 160ms ease',
                        }}
                      >
                        Xem VOD
                      </Button>
                    </Stack>
                  </Box>
                )
              })}
            </Stack>
          )}
        </>
      )}
    </Box>
  )
}
