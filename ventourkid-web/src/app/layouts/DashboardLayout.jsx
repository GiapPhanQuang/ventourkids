import { useEffect, useState } from 'react'
import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import {
  AppBar,
  Avatar,
  Badge,
  Box,
  Divider,
  Drawer,
  IconButton,
  List,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  Stack,
  Toolbar,
  Tooltip,
  Typography,
} from '@mui/material'
import AccountBalanceOutlinedIcon from '@mui/icons-material/AccountBalanceOutlined'
import AdminPanelSettingsOutlinedIcon from '@mui/icons-material/AdminPanelSettingsOutlined'
import DashboardOutlinedIcon from '@mui/icons-material/DashboardOutlined'
import FactCheckOutlinedIcon from '@mui/icons-material/FactCheckOutlined'
import HowToRegOutlinedIcon from '@mui/icons-material/HowToRegOutlined'
import GpsFixedOutlinedIcon from '@mui/icons-material/GpsFixedOutlined'
import LocationOnOutlinedIcon from '@mui/icons-material/LocationOnOutlined'
import HistoryOutlinedIcon from '@mui/icons-material/HistoryOutlined'
import SettingsOutlinedIcon from '@mui/icons-material/SettingsOutlined'
import ContactMailOutlinedIcon from '@mui/icons-material/ContactMailOutlined'
import StorageOutlinedIcon from '@mui/icons-material/StorageOutlined'
import BugReportOutlinedIcon from '@mui/icons-material/BugReportOutlined'
import LogoutIcon from '@mui/icons-material/Logout'
import MenuIcon from '@mui/icons-material/Menu'
import NotificationsNoneOutlinedIcon from '@mui/icons-material/NotificationsNoneOutlined'
import PersonOutlineOutlinedIcon from '@mui/icons-material/PersonOutlineOutlined'
import RuleOutlinedIcon from '@mui/icons-material/RuleOutlined'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import SupervisorAccountOutlinedIcon from '@mui/icons-material/SupervisorAccountOutlined'
import LiveTvOutlinedIcon from '@mui/icons-material/LiveTvOutlined'
import LocalActivityOutlinedIcon from '@mui/icons-material/LocalActivityOutlined'
import CardTravelOutlinedIcon from '@mui/icons-material/CardTravelOutlined'
import MapOutlinedIcon from '@mui/icons-material/MapOutlined'
import VideocamOutlinedIcon from '@mui/icons-material/VideocamOutlined'
import OndemandVideoOutlinedIcon from '@mui/icons-material/OndemandVideoOutlined'
import AutoAwesomeOutlinedIcon from '@mui/icons-material/AutoAwesomeOutlined'
import LightbulbOutlinedIcon from '@mui/icons-material/LightbulbOutlined'
import PermMediaOutlinedIcon from '@mui/icons-material/PermMediaOutlined'
import MenuBookOutlinedIcon from '@mui/icons-material/MenuBookOutlined'
import ReportProblemOutlinedIcon from '@mui/icons-material/ReportProblemOutlined'
import { getUnreadNotificationCount } from '../../features/notification/api/notificationApi'
import { connectNotificationStream } from '../../features/notification/api/notificationStream'
import NotificationBellPopover from '../../features/notification/components/NotificationBellPopover'
import { useNotificationBadgeStore } from '../../features/notification/store/notificationBadgeStore'
import ArticleOutlinedIcon from '@mui/icons-material/ArticleOutlined'
import BadgeOutlinedIcon from '@mui/icons-material/BadgeOutlined'
import ApartmentOutlinedIcon from '@mui/icons-material/ApartmentOutlined'
import AirportShuttleOutlinedIcon from '@mui/icons-material/AirportShuttleOutlined'
import AssignmentOutlinedIcon from '@mui/icons-material/AssignmentOutlined'
import TaskAltOutlinedIcon from '@mui/icons-material/TaskAltOutlined'
import FlagOutlinedIcon from '@mui/icons-material/FlagOutlined'
import InsightsOutlinedIcon from '@mui/icons-material/InsightsOutlined'
import HomeOutlinedIcon from '@mui/icons-material/HomeOutlined'
import OpenInNewOutlinedIcon from '@mui/icons-material/OpenInNewOutlined'
import { toast } from 'sonner'

import { useAuthStore } from '../../features/auth/store/authStore'
import { getUserRole, hasAnyPermission, PERMISSIONS, ROLE_LABELS, USER_ROLES } from '../../features/auth/accessControl'
import { useAiChatBubbleStore } from '../../features/ai-assistant/store/aiChatBubbleStore'
import { BRAND_MARK_SRC } from '../../shared/branding/brandAssets'
import LanguageSwitcher from '../../shared/i18n/LanguageSwitcher'

const drawerWidth = 260

const schoolNavSections = [
  {
    label: 'Tổng quan',
    items: [
      { label: 'Dashboard', path: '/dashboard', icon: DashboardOutlinedIcon, permission: PERMISSIONS.DASHBOARD_SCHOOL_VIEW },
    ],
  },
  {
    label: 'Tour & Booking',
    items: [
      { label: 'Danh sách booking', path: '/school-rep/bookings', icon: FactCheckOutlinedIcon, permission: PERMISSIONS.TOUR_REQUEST_VIEW },
      { label: 'Theo dõi Live', path: '/tracking', icon: LocationOnOutlinedIcon, permission: PERMISSIONS.TRACKING_VIEW },
      { label: 'Lịch sử điểm danh', path: '/attendance/history', icon: HowToRegOutlinedIcon, permission: PERMISSIONS.ATTENDANCE_OPERATE },
      { label: 'Livestream', path: '/school-rep/livestream', icon: LiveTvOutlinedIcon, permission: PERMISSIONS.LIVESTREAM_VIEW },
      { label: 'Ảnh tour', path: '/school-rep/media', icon: PermMediaOutlinedIcon },
      { label: 'Sự cố', path: '/school-rep/incidents', icon: ReportProblemOutlinedIcon, permission: PERMISSIONS.INCIDENT_VIEW },
    ],
  },
  {
    label: 'Dữ liệu',
    items: [
      { label: 'Danh sách học sinh', path: '/students', icon: PersonOutlineOutlinedIcon, permission: PERMISSIONS.ROSTER_VIEW },
    ],
  },
  {
    label: 'Khám phá',
    items: [
      { label: 'Trang chủ', path: '/home', icon: HomeOutlinedIcon },
      { label: 'Gói tour', path: '/tour-packages', icon: CardTravelOutlinedIcon },
      { label: 'Tin tức', path: '/blog', icon: ArticleOutlinedIcon },
      { label: 'Liên hệ', path: '/contact', icon: ContactMailOutlinedIcon },
    ],
  },
  {
    label: 'Hỗ trợ',
    items: [
      { label: 'Trợ lý AI', icon: LightbulbOutlinedIcon, openAiChat: true },
    ],
  },
  {
    label: 'Tài khoản',
    items: [
      { label: 'Hồ sơ trường', path: '/profile', icon: AccountBalanceOutlinedIcon },
    ],
  },
]

const adminNavSections = [
  {
    label: 'Tổng quan',
    items: [
      { label: 'Bảng điều khiển', path: '/dashboard', icon: DashboardOutlinedIcon, permission: PERMISSIONS.DASHBOARD_ADMIN_VIEW },
    ],
  },
  {
    label: 'Quản trị',
    items: [
      { label: 'Trường học', path: '/management/schools', icon: SchoolOutlinedIcon, permission: PERMISSIONS.SCHOOL_MANAGE },
      { label: 'Người dùng', path: '/management/users', icon: PersonOutlineOutlinedIcon, permission: PERMISSIONS.ACCOUNT_MANAGE },
      { label: 'Vai trò & quyền', path: '/management/roles', icon: AdminPanelSettingsOutlinedIcon, permission: PERMISSIONS.ROLE_MANAGE },
      { label: 'Phiên đăng nhập', path: '/management/sessions', icon: SupervisorAccountOutlinedIcon, permission: PERMISSIONS.SESSION_MANAGE },
    ],
  },
  {
    label: 'Vận hành',
    items: [
      { label: 'Kế hoạch vận hành', path: '/operator/operation-plans', icon: AssignmentOutlinedIcon, permission: PERMISSIONS.OPERATIONPLAN_VIEW },
      { label: 'Duyệt kế hoạch vận hành', path: '/tour-manager/operation-plans', icon: TaskAltOutlinedIcon, permission: PERMISSIONS.OPERATIONPLAN_APPROVE },
      { label: 'Soạn mẫu hợp đồng', path: '/tour-manager/contract-templates', icon: ArticleOutlinedIcon, permission: PERMISSIONS.CONTRACT_APPROVE },
      { label: 'Báo cáo sau tour', path: '/tour-manager/post-tour-reports', icon: FlagOutlinedIcon, permission: PERMISSIONS.OPERATIONPLAN_VIEW },
      { label: 'Lịch sử điểm danh', path: '/attendance/history', icon: HowToRegOutlinedIcon, permission: PERMISSIONS.ATTENDANCE_OPERATE },
      { label: 'Theo dõi Live', path: '/tracking', icon: LocationOnOutlinedIcon, permission: PERMISSIONS.TRACKING_VIEW },
      { label: 'Thiết bị GPS', path: '/management/gps-devices', icon: GpsFixedOutlinedIcon, permission: PERMISSIONS.GPS_DEVICE_MANAGE },
      { label: 'Gán thiết bị GPS', path: '/operations/gps-assignments', icon: GpsFixedOutlinedIcon, permission: PERMISSIONS.TRACKING_ASSIGN },
      { label: 'Thay thiết bị GPS', path: '/operations/gps-replacements', icon: GpsFixedOutlinedIcon, permission: PERMISSIONS.TRACKING_REPLACE },
      { label: 'Livestream', path: '/operations/live', icon: LiveTvOutlinedIcon, permission: PERMISSIONS.LIVESTREAM_VIEW },
      { label: 'Quản lý sự cố', path: '/tour-manager/incidents', icon: ReportProblemOutlinedIcon, permission: PERMISSIONS.INCIDENT_MANAGE },
      { label: 'Duyệt media', path: '/management/media-review', icon: RuleOutlinedIcon, permission: PERMISSIONS.MEDIA_MODERATE },
      { label: 'Kho media S3', path: '/management/media', icon: PermMediaOutlinedIcon, permission: PERMISSIONS.MEDIA_MANAGE },
      { label: 'Media bài viết', path: '/management/media?prefix=blog-media/', icon: ArticleOutlinedIcon, permission: PERMISSIONS.MEDIA_MANAGE },
      { label: 'Nhật ký kiểm toán', path: '/management/audit-logs', icon: HistoryOutlinedIcon, permission: PERMISSIONS.AUDIT_LOG_VIEW },
      { label: 'Chính sách hệ thống', path: '/management/system-policies', icon: SettingsOutlinedIcon, permission: PERMISSIONS.SYSTEM_POLICY_MANAGE },
      { label: 'Liên hệ công khai', path: '/management/contact-site', icon: ContactMailOutlinedIcon, permission: PERMISSIONS.SYSTEM_POLICY_MANAGE },
      { label: 'Trợ lý AI', path: '/management/ai-assistant', icon: LightbulbOutlinedIcon, permission: PERMISSIONS.AI_CHATBOT_MANAGE },
      { label: 'Kho tri thức AI', path: '/management/ai-knowledge-chunks', icon: MenuBookOutlinedIcon, permission: PERMISSIONS.AI_CHATBOT_MANAGE },
      { label: 'Blog & tin tức', path: '/management/blog-posts', icon: ArticleOutlinedIcon, permission: PERMISSIONS.BLOG_MANAGE },
      { label: 'Lưu trữ dữ liệu', path: '/management/retention-policies', icon: StorageOutlinedIcon, permission: PERMISSIONS.DATA_RETENTION_MANAGE },
      { label: 'Công cụ nhà phát triển', path: '/management/dev-tools', icon: BugReportOutlinedIcon, permission: PERMISSIONS.DATA_RETENTION_MANAGE },
    ],
  },
  {
    label: 'Danh mục tour',
    items: [
      { label: 'Đối tác điểm đến', path: '/management/destinations', icon: MapOutlinedIcon, permission: PERMISSIONS.DESTINATION_VIEW },
      { label: 'Hoạt động trải nghiệm', path: '/management/activities', icon: LocalActivityOutlinedIcon, permission: PERMISSIONS.ACTIVITY_VIEW },
      { label: 'Gói tour', path: '/management/tour-packages', icon: CardTravelOutlinedIcon, permission: PERMISSIONS.TOURPACKAGE_VIEW },
    ],
  },
  {
    label: 'Nguồn lực',
    items: [
      { label: 'Hướng dẫn viên', path: '/management/tour-guides', icon: BadgeOutlinedIcon, permission: PERMISSIONS.TOURGUIDE_VIEW },
      { label: 'Nhà xe đối tác', path: '/management/transport-providers', icon: ApartmentOutlinedIcon, permission: PERMISSIONS.TRANSPORT_PROVIDER_VIEW },
      { label: 'Xe', path: '/management/vehicles', icon: AirportShuttleOutlinedIcon, permission: PERMISSIONS.VEHICLE_VIEW },
      { label: 'Thiết bị giám sát', path: '/management/trackers', icon: GpsFixedOutlinedIcon, permission: PERMISSIONS.TRACKER_VIEW },
    ],
  },
]

const staffNavSections = [
  {
    label: 'Không gian làm việc',
    items: [
      { label: 'Dashboard', path: '/dashboard', icon: DashboardOutlinedIcon, permission: PERMISSIONS.DASHBOARD_STAFF_VIEW },
      { label: 'Booking cần xử lý', path: '/sales/bookings', icon: FactCheckOutlinedIcon, permission: PERMISSIONS.BOOKING_VIEW, roles: [USER_ROLES.SALES_STAFF] },
      { label: 'Theo dõi booking', path: '/sales/bookings', icon: FactCheckOutlinedIcon, permission: PERMISSIONS.BOOKING_VIEW, roles: [USER_ROLES.TOUR_MANAGER, USER_ROLES.TOUR_OPERATOR_STAFF] },
      { label: 'Phân tích', path: '/sales/analytics', icon: InsightsOutlinedIcon, permission: PERMISSIONS.BOOKING_VIEW, roles: [USER_ROLES.SALES_STAFF] },
      { label: 'Kế hoạch vận hành', path: '/operator/operation-plans', icon: AssignmentOutlinedIcon, permission: PERMISSIONS.OPERATIONPLAN_VIEW },
      { label: 'Duyệt kế hoạch vận hành', path: '/tour-manager/operation-plans', icon: TaskAltOutlinedIcon, permission: PERMISSIONS.OPERATIONPLAN_APPROVE },
      { label: 'Soạn mẫu hợp đồng', path: '/tour-manager/contract-templates', icon: ArticleOutlinedIcon, permission: PERMISSIONS.CONTRACT_APPROVE, roles: [USER_ROLES.TOUR_MANAGER] },
      { label: 'Báo cáo sau tour', path: '/tour-manager/post-tour-reports', icon: FlagOutlinedIcon, permission: PERMISSIONS.OPERATIONPLAN_VIEW },
      { label: 'Danh sách học sinh', path: '/students', icon: PersonOutlineOutlinedIcon, permission: PERMISSIONS.ROSTER_VIEW },
      { label: 'Lịch sử điểm danh', path: '/attendance/history', icon: HowToRegOutlinedIcon, permission: PERMISSIONS.ATTENDANCE_OPERATE },
      { label: 'Theo dõi Live', path: '/tracking', icon: LocationOnOutlinedIcon, permission: PERMISSIONS.TRACKING_VIEW },
      { label: 'Livestream', path: '/operations/live', icon: LiveTvOutlinedIcon, permission: PERMISSIONS.LIVESTREAM_VIEW },
      { label: 'Quản lý sự cố', path: '/tour-manager/incidents', icon: ReportProblemOutlinedIcon, permission: PERMISSIONS.INCIDENT_MANAGE },
      { label: 'Duyệt media', path: '/management/media-review', icon: RuleOutlinedIcon, permission: PERMISSIONS.MEDIA_MODERATE },
      { label: 'Đối tác điểm đến', path: '/management/destinations', icon: MapOutlinedIcon, permission: PERMISSIONS.DESTINATION_VIEW },
      { label: 'Hoạt động trải nghiệm', path: '/management/activities', icon: LocalActivityOutlinedIcon, permission: PERMISSIONS.ACTIVITY_VIEW },
      { label: 'Gói tour', path: '/management/tour-packages', icon: CardTravelOutlinedIcon, permission: PERMISSIONS.TOURPACKAGE_VIEW },
      { label: 'Blog & tin tức', path: '/management/blog-posts', icon: ArticleOutlinedIcon, permission: PERMISSIONS.BLOG_MANAGE },
      { label: 'Hướng dẫn viên', path: '/management/tour-guides', icon: BadgeOutlinedIcon, permission: PERMISSIONS.TOURGUIDE_VIEW },
      { label: 'Nhà xe đối tác', path: '/management/transport-providers', icon: ApartmentOutlinedIcon, permission: PERMISSIONS.TRANSPORT_PROVIDER_VIEW },
      { label: 'Xe', path: '/management/vehicles', icon: AirportShuttleOutlinedIcon, permission: PERMISSIONS.VEHICLE_VIEW },
      { label: 'Thiết bị giám sát', path: '/management/trackers', icon: GpsFixedOutlinedIcon, permission: PERMISSIONS.TRACKER_VIEW },
      { label: 'Hồ sơ', path: '/profile', icon: PersonOutlineOutlinedIcon },
    ],
  },
  {
    label: 'Hỗ trợ',
    items: [
      { label: 'Trợ lý AI', icon: LightbulbOutlinedIcon, openAiChat: true },
    ],
  },
]

const parentNavSections = [
  {
    label: 'Không gian làm việc',
    items: [
      { label: 'Dashboard', path: '/dashboard', icon: DashboardOutlinedIcon },
    ],
  },
  {
    label: 'Tiện ích nhanh',
    items: [
      { label: 'Bản đồ theo dõi', path: '/tracking', icon: MapOutlinedIcon },
      { label: 'Xem trực tiếp', path: '/operations/live', icon: VideocamOutlinedIcon },
      { label: 'Xem lại VOD', path: '/parent/vod', icon: OndemandVideoOutlinedIcon },
      { label: 'Trợ lý Ventour', icon: AutoAwesomeOutlinedIcon, openAiChat: true },
    ],
  },
  {
    label: 'Tài khoản',
    items: [
      { label: 'Hồ sơ', path: '/profile', icon: PersonOutlineOutlinedIcon },
    ],
  },
]


const rolePresentation = {
  [USER_ROLES.ADMIN]: {
    workspace: 'Quản trị hệ thống',
    contextTitle: 'Quản trị VentourKids',
    contextSubtitle: 'Quản trị nền tảng, truy cập và hoạt động hệ thống',
    fallbackName: 'Quản trị viên',
    roleLabel: 'Quản trị viên',
    homePath: '/dashboard',
  },
  [USER_ROLES.SCHOOL_REPRESENTATIVE]: {
    workspace: 'School Management',
    contextTitle: 'Nhà trường',
    contextSubtitle: 'Không gian điều phối tour của nhà trường',
    fallbackName: 'Đại diện nhà trường',
    roleLabel: 'Đại diện nhà trường',
    homePath: '/dashboard',
  },
  [USER_ROLES.PARENT]: {
    workspace: 'Parent Portal',
    contextTitle: 'Phụ huynh',
    contextSubtitle: 'Theo dõi hành trình và các thông báo mới nhất',
    fallbackName: 'Phụ huynh',
    roleLabel: 'Phụ huynh',
    homePath: '/dashboard',
  },
}

const fallbackPresentation = {
  workspace: 'VentourKids Portal',
  contextTitle: 'VentourKids',
  contextSubtitle: 'Tài khoản chưa được gán không gian làm việc',
  fallbackName: 'Người dùng',
  roleLabel: 'Chưa xác định vai trò',
  homePath: '/dashboard',
}

for (const role of [USER_ROLES.SALES_STAFF, USER_ROLES.TEACHER, USER_ROLES.TOUR_MANAGER, USER_ROLES.TOUR_OPERATOR_STAFF]) {
  rolePresentation[role] = {
    workspace: 'Operations Portal',
    contextTitle: 'VentourKids Operations',
    contextSubtitle: 'Không gian làm việc theo vai trò và nhiệm vụ được giao',
    fallbackName: ROLE_LABELS[role],
    roleLabel: ROLE_LABELS[role],
    homePath: '/dashboard',
  }
}

function getVisibleSections(user) {
  const role = getUserRole(user)
  const source = role === USER_ROLES.ADMIN
    ? adminNavSections
    : role === USER_ROLES.SCHOOL_REPRESENTATIVE 
      ? schoolNavSections 
      : role === USER_ROLES.PARENT 
        ? parentNavSections 
        : staffNavSections
  return source
    .map((section) => ({
      ...section,
      items: section.items.filter((item) => {
        const roleAllowed = !item.roles || item.roles.includes(role)
        return roleAllowed && hasAnyPermission(user, item.permission ? [item.permission] : [])
      }),
    }))
    .filter((section) => section.items.length)
}

function getInitials(name) {
  return name.split(' ').filter(Boolean).slice(-2).map((part) => part[0]).join('').toUpperCase()
}

function SidebarContent({ onNavigate, user }) {
  const role = getUserRole(user)
  const presentation = rolePresentation[role] ?? fallbackPresentation
  const displayName = user?.name || presentation.fallbackName
  const navSections = getVisibleSections(user)
  const openChat = useAiChatBubbleStore((state) => state.openChat)

  return (
    <Box sx={{ bgcolor: '#0F1C2C', color: '#FFFFFF', display: 'flex', flexDirection: 'column', height: '100%' }}>
      <Box
        component={NavLink}
        to={presentation.homePath || '/dashboard'}
        onClick={onNavigate}
        aria-label="Về dashboard"
        sx={{
          color: 'inherit',
          display: 'block',
          px: 3,
          py: 2.25,
          textDecoration: 'none',
          transition: 'background-color .15s ease',
          '&:hover': { bgcolor: 'rgba(255,255,255,.04)' },
        }}
      >
        <Stack direction="row" spacing={1.25} sx={{ alignItems: 'center' }}>
          <Box component="img" src={BRAND_MARK_SRC} alt="" aria-hidden="true" sx={{ borderRadius: '50%', height: 38, objectFit: 'contain', width: 38 }} />
          <Typography variant="h5" sx={{ fontWeight: 800, letterSpacing: '-0.5px' }}>VentourKids</Typography>
        </Stack>
        <Typography sx={{ color: '#90A4BC', mt: 0.25 }} variant="caption">{presentation.workspace}</Typography>
      </Box>
      <Divider sx={{ borderColor: 'rgba(255,255,255,.1)' }} />
      <Box className="sidebar-scroll-hide" sx={{ flex: 1, overflowY: 'auto', py: 1.5 }}>
        {navSections.map((section) => (
          <Box key={section.label} sx={{ mb: 1.25 }}>
            <Typography
              sx={{ color: '#778598', display: 'block', fontSize: 10, fontWeight: 700, letterSpacing: 1.1, px: 3, py: 1, textTransform: 'uppercase' }}
            >
              {section.label}
            </Typography>
            <List disablePadding sx={{ px: 1.25 }}>
              {section.items.map((item) => {
                const Icon = item.icon
                const itemKey = item.path || item.label

                if (item.openAiChat) {
                  return (
                    <ListItemButton
                      key={itemKey}
                      onClick={() => {
                        openChat()
                        onNavigate?.()
                      }}
                      sx={{
                        borderLeft: '3px solid transparent',
                        borderRadius: 1,
                        color: '#BAC8DC',
                        mb: 0.25,
                        minHeight: 42,
                        px: 1.75,
                        '&:hover': { bgcolor: 'rgba(144,205,244,.08)', color: '#FFFFFF' },
                      }}
                    >
                      <ListItemIcon sx={{ color: 'inherit', minWidth: 38 }}><Icon fontSize="small" /></ListItemIcon>
                      <ListItemText primary={item.label} primaryTypographyProps={{ fontSize: 13, fontWeight: 600 }} />
                    </ListItemButton>
                  )
                }

                if (item.external) {
                  return (
                    <ListItemButton
                      key={itemKey}
                      component="a"
                      href={item.path}
                      target="_blank"
                      rel="noopener noreferrer"
                      onClick={onNavigate}
                      sx={{
                        borderLeft: '3px solid transparent',
                        borderRadius: 1,
                        color: '#BAC8DC',
                        mb: 0.25,
                        minHeight: 42,
                        px: 1.75,
                        '&:hover': { bgcolor: 'rgba(144,205,244,.08)', color: '#FFFFFF' },
                      }}
                    >
                      <ListItemIcon sx={{ color: 'inherit', minWidth: 38 }}><Icon fontSize="small" /></ListItemIcon>
                      <ListItemText
                        primary={(
                          <Box component="span" sx={{ alignItems: 'center', display: 'inline-flex', gap: 0.5 }}>
                            {item.label}
                            <OpenInNewOutlinedIcon sx={{ fontSize: 13, opacity: 0.65 }} />
                          </Box>
                        )}
                        primaryTypographyProps={{ fontSize: 13, fontWeight: 600 }}
                      />
                    </ListItemButton>
                  )
                }

                return (
                  <ListItemButton
                    key={itemKey}
                    component={NavLink}
                    to={item.path}
                    onClick={onNavigate}
                    sx={{
                      borderLeft: '3px solid transparent',
                      borderRadius: 1,
                      color: '#BAC8DC',
                      mb: 0.25,
                      minHeight: 42,
                      px: 1.75,
                      '&:hover': { bgcolor: 'rgba(144,205,244,.08)', color: '#FFFFFF' },
                      '&.active': { bgcolor: '#1B3A4B', borderLeftColor: '#4299E1', color: '#FFFFFF' },
                    }}
                  >
                    <ListItemIcon sx={{ color: 'inherit', minWidth: 38 }}><Icon fontSize="small" /></ListItemIcon>
                    <ListItemText primary={item.label} primaryTypographyProps={{ fontSize: 13, fontWeight: 600 }} />
                  </ListItemButton>
                )
              })}
            </List>
          </Box>
        ))}
      </Box>
      <Divider sx={{ borderColor: 'rgba(255,255,255,.1)' }} />
      <Stack direction="row" spacing={1.25} sx={{ alignItems: 'center', p: 2 }}>
        <Avatar sx={{ bgcolor: '#2B6CB0', height: 38, width: 38 }}>{getInitials(displayName)}</Avatar>
        <Box sx={{ minWidth: 0 }}>
          <Typography noWrap variant="body2" sx={{ fontWeight: 700 }}>{displayName}</Typography>
          <Typography noWrap sx={{ color: '#90A4BC' }} variant="caption">{presentation.roleLabel}</Typography>
        </Box>
      </Stack>
    </Box>
  )
}

function DashboardLayout() {
  const [mobileOpen, setMobileOpen] = useState(false)
  const [bellAnchorEl, setBellAnchorEl] = useState(null)
  const unreadCount = useNotificationBadgeStore((s) => s.unreadCount)
  const hydrateUnreadCount = useNotificationBadgeStore((s) => s.hydrateUnreadCount)
  const bumpUnreadCount = useNotificationBadgeStore((s) => s.bumpUnreadCount)
  const setUnreadCount = useNotificationBadgeStore((s) => s.setUnreadCount)
  const resetUnread = useNotificationBadgeStore((s) => s.resetUnread)
  const logout = useAuthStore((state) => state.logout)
  const user = useAuthStore((state) => state.user)
  const navigate = useNavigate()
  const role = getUserRole(user)
  const presentation = rolePresentation[role] ?? fallbackPresentation
  const displayName = user?.name || presentation.fallbackName
  const contextTitle = role === USER_ROLES.SCHOOL_REPRESENTATIVE
    ? user?.schoolName || presentation.contextTitle
    : presentation.contextTitle
  const bellOpen = Boolean(bellAnchorEl)

  useEffect(() => {
    let cancelled = false

    getUnreadNotificationCount()
      .then((data) => {
        if (cancelled) return
        hydrateUnreadCount(data?.unreadCount ?? 0)
      })
      .catch(() => {
        if (!cancelled) hydrateUnreadCount(0)
      })

    // Single app-wide SSE connection for the badge + inbox fan-out.
    const stream = connectNotificationStream((message) => {
      if (message?.type === 'NOTIFICATION_CREATED') {
        bumpUnreadCount(message?.unreadCount)
        if (message.notification) {
          const n = message.notification
          toast.message(n.title || 'Thông báo mới', {
            description: n.body || undefined,
            action: n.payload?.actionPath
              ? {
                  label: 'Mở',
                  onClick: () => navigate(n.payload.actionPath),
                }
              : undefined,
          })
          window.dispatchEvent(new CustomEvent('notifications-created', { detail: message }))
        }
        return
      }
      if (message?.type === 'UNREAD_COUNT') {
        setUnreadCount(message?.unreadCount)
        window.dispatchEvent(new CustomEvent('notifications-unread-updated', {
          detail: { unreadCount: message?.unreadCount },
        }))
        return
      }
      // CONNECTED: hydrate without clobbering a higher live badge.
      hydrateUnreadCount(message?.unreadCount)
    })

    return () => {
      cancelled = true
      stream.disconnect()
    }
  }, [bumpUnreadCount, hydrateUnreadCount, navigate, setUnreadCount])

  const handleLogout = async () => {
    try {
      await logout()
    } finally {
      resetUnread()
      navigate('/login', { replace: true })
    }
  }

  return (
    <Box sx={{ bgcolor: 'background.default', display: 'flex', minHeight: '100vh' }}>
      <AppBar
        color="inherit"
        elevation={0}
        position="fixed"
        sx={{
          borderBottom: '1px solid',
          borderColor: 'divider',
          ml: { lg: `${drawerWidth}px` },
          width: { lg: `calc(100% - ${drawerWidth}px)` },
          zIndex: (theme) => theme.zIndex.drawer - 1,
        }}
      >
        <Toolbar sx={{ minHeight: { xs: 64, md: 72 }, px: { xs: 2, md: 3 } }}>
          <IconButton
            aria-label="Mở menu điều hướng"
            edge="start"
            onClick={() => setMobileOpen(true)}
            sx={{ display: { lg: 'none' }, mr: 1 }}
          >
            <MenuIcon />
          </IconButton>
          <Box sx={{ flex: 1, minWidth: 0 }}>
            <Typography noWrap variant="subtitle1" sx={{ fontWeight: 700 }}>{contextTitle}</Typography>
            <Typography color="text.secondary" noWrap variant="caption">{presentation.contextSubtitle}</Typography>
          </Box>
          <Box sx={{ display: { xs: 'none', sm: 'block' }, mr: 1 }}>
            <LanguageSwitcher variant="dashboard" />
          </Box>
          <Tooltip title="Thông báo">
            <IconButton
              aria-label={unreadCount > 0 ? `Thông báo, có ${unreadCount} chưa đọc` : 'Thông báo'}
              aria-expanded={bellOpen ? 'true' : undefined}
              aria-haspopup="true"
              onClick={(event) => setBellAnchorEl(event.currentTarget)}
            >
              {unreadCount > 0 ? (
                <Badge
                  key={unreadCount}
                  badgeContent={unreadCount > 99 ? '99+' : unreadCount}
                  color="error"
                  max={99}
                  showZero={false}
                >
                  <NotificationsNoneOutlinedIcon />
                </Badge>
              ) : (
                <NotificationsNoneOutlinedIcon />
              )}
            </IconButton>
          </Tooltip>
          <NotificationBellPopover
            anchorEl={bellAnchorEl}
            open={bellOpen}
            unreadCount={unreadCount}
            onClose={() => setBellAnchorEl(null)}
            onUnreadChange={setUnreadCount}
          />
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center', ml: 1.5 }}>
            <Avatar sx={{ bgcolor: 'primary.main', height: 36, width: 36 }}>{getInitials(displayName)}</Avatar>
            <Box sx={{ display: { xs: 'none', md: 'block' } }}>
              <Typography variant="body2" sx={{ fontWeight: 700, lineHeight: 1.2 }}>{displayName}</Typography>
              <Typography color="text.secondary" variant="caption">{presentation.roleLabel}</Typography>
            </Box>
          </Stack>
          <Tooltip title="Đăng xuất">
            <IconButton aria-label="Đăng xuất" onClick={handleLogout} sx={{ ml: 0.75 }}>
              <LogoutIcon fontSize="small" />
            </IconButton>
          </Tooltip>
        </Toolbar>
      </AppBar>

      <Box component="nav" sx={{ flexShrink: { lg: 0 }, width: { lg: drawerWidth } }}>
        <Drawer
          ModalProps={{ keepMounted: true }}
          open={mobileOpen}
          onClose={() => setMobileOpen(false)}
          sx={{
            display: { xs: 'block', lg: 'none' },
            '& .MuiDrawer-paper': {
              boxSizing: 'border-box',
              width: drawerWidth,
              overflow: 'hidden',
              scrollbarWidth: 'none',
              msOverflowStyle: 'none',
              '&::-webkit-scrollbar': { display: 'none', width: 0, height: 0 },
            },
          }}
        >
          <SidebarContent onNavigate={() => setMobileOpen(false)} user={user} />
        </Drawer>
        <Drawer
          open
          variant="permanent"
          sx={{
            display: { xs: 'none', lg: 'block' },
            '& .MuiDrawer-paper': {
              border: 0,
              boxSizing: 'border-box',
              width: drawerWidth,
              overflow: 'hidden',
              scrollbarWidth: 'none',
              msOverflowStyle: 'none',
              '&::-webkit-scrollbar': { display: 'none', width: 0, height: 0 },
            },
          }}
        >
          <SidebarContent user={user} />
        </Drawer>
      </Box>

      <Box component="main" sx={{ flexGrow: 1, minWidth: 0 }}>
        <Toolbar sx={{ minHeight: { xs: 64, md: 72 } }} />
        <Box sx={{ maxWidth: 1600, mx: 'auto', p: { xs: 2, md: 3 } }}>
          <Outlet />
        </Box>
      </Box>
    </Box>
  )
}

export default DashboardLayout
