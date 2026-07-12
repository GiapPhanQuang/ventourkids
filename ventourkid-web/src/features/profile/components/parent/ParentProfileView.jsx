import { useEffect, useState } from 'react'
import { Box, Tab, Tabs } from '@mui/material'
import PersonOutlinedIcon from '@mui/icons-material/PersonOutlined'
import ChildCareOutlinedIcon from '@mui/icons-material/ChildCareOutlined'
import SecurityOutlinedIcon from '@mui/icons-material/SecurityOutlined'

import ParentProfileHeader from './ParentProfileHeader'
import ParentProfileInfoCard from './ParentProfileInfoCard'
import ParentConnectedChildrenCard from './ParentConnectedChildrenCard'
import ParentSecuritySettingsCard from './ParentSecuritySettingsCard'
import { getLinkedChildren } from '../../../dashboard/api/parentDashboardApi'

function ParentProfileView({ profile, user, onProfileUpdated }) {
  const [activeTab, setActiveTab] = useState(0)
  const [childrenList, setChildrenList] = useState([])
  const [loadingChildren, setLoadingChildren] = useState(true)

  useEffect(() => {
    let active = true
    const timer = setTimeout(() => {
      if (active) setLoadingChildren(true)
    }, 0)

    getLinkedChildren()
      .then((items) => {
        if (active) {
          setChildrenList(Array.isArray(items) ? items : [])
        }
      })
      .catch(() => {
        if (active) {
          setChildrenList([])
        }
      })
      .finally(() => {
        if (active) setLoadingChildren(false)
      })

    return () => {
      active = false
      clearTimeout(timer)
    }
  }, [])

  return (
    <Box sx={{ maxWidth: 1200, mx: 'auto', py: 1 }}>
      {/* Premium Hero Banner */}
      <ParentProfileHeader
        profile={profile}
        user={user}
        childrenCount={childrenList.length}
      />

      {/* Styled Tabs Navigation */}
      <Box
        sx={{
          borderBottom: '1px solid',
          borderColor: 'divider',
          mb: 4,
        }}
      >
        <Tabs
          value={activeTab}
          onChange={(e, newVal) => setActiveTab(newVal)}
          variant="scrollable"
          scrollButtons="auto"
          sx={{
            '& .MuiTab-root': {
              fontWeight: 800,
              fontSize: '0.95rem',
              py: 2,
              px: 3,
              textTransform: 'none',
              borderRadius: '12px 12px 0 0',
              minHeight: 52,
            },
          }}
        >
          <Tab
            icon={<PersonOutlinedIcon sx={{ fontSize: 20 }} />}
            iconPosition="start"
            label="Thông tin cá nhân"
          />
          <Tab
            icon={<ChildCareOutlinedIcon sx={{ fontSize: 20 }} />}
            iconPosition="start"
            label={`Học sinh liên kết (${childrenList.length})`}
          />
          <Tab
            icon={<SecurityOutlinedIcon sx={{ fontSize: 20 }} />}
            iconPosition="start"
            label="Cài đặt & Bảo mật"
          />
        </Tabs>
      </Box>

      {/* Tab Contents */}
      {activeTab === 0 && (
        <ParentProfileInfoCard
          profile={profile}
          user={user}
          onProfileUpdated={onProfileUpdated}
        />
      )}

      {activeTab === 1 && (
        <ParentConnectedChildrenCard
          childrenList={childrenList}
          loading={loadingChildren}
        />
      )}

      {activeTab === 2 && <ParentSecuritySettingsCard />}
    </Box>
  )
}

export default ParentProfileView
