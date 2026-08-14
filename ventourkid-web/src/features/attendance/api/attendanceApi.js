import { axiosClient } from '../../../core/network/axiosClient'

const unwrap = (response) => response.data?.data ?? response.data

export const listActiveAttendanceTours = async () =>
  unwrap(await axiosClient.get('/v1/attendance/active-tours'))

export const listUpcomingAttendanceTours = async (days = 30) =>
  unwrap(await axiosClient.get('/v1/attendance/upcoming-tours', { params: { days } }))

export const listAttendanceTourHistory = async (days = 30) =>
  unwrap(await axiosClient.get('/v1/attendance/tour-history', { params: { days } }))

export const getTourAttendanceHistory = async (tourId) =>
  unwrap(await axiosClient.get(`/v1/attendance/active-tours/${tourId}/history`))
