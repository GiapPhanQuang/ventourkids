export const managementMenu = [
  {
    label: 'GPS Devices',
    path: '/management/gps-devices',
    permission: 'GPS_DEVICE_VIEW',
  },
  {
    label: 'Tour Programs',
    path: '/management/tour-catalog',
    permission: 'TOUR_PROGRAM_VIEW',
  },
  {
    label: 'Audit Logs',
    path: '/management/audit-logs',
    permission: 'AUDIT_LOG_VIEW',
  },
  {
    label: 'Sessions',
    path: '/management/sessions',
    permission: 'SESSION_MANAGE',
  },
  {
    label: 'System Policies',
    path: '/management/system-policies',
    permission: 'SYSTEM_POLICY_MANAGE',
  },
  {
    label: 'Data Retention',
    path: '/management/retention-policies',
    permission: 'DATA_RETENTION_MANAGE',
  },
]
