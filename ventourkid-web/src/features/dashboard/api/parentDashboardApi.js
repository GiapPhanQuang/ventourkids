import { axiosClient } from '../../../core/network/axiosClient'

const unwrap = (response) => response.data?.data ?? response.data

export const getLinkedChildren = async () =>
  unwrap(await axiosClient.get('/v1/parents/children'))
