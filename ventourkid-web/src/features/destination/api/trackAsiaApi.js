import { axiosClient } from '../../../core/network/axiosClient'

function toAbortError() {
  const error = new Error('Request aborted')
  error.name = 'AbortError'
  return error
}

async function requestTrackAsia(path, params, signal) {
  let response
  try {
    response = await axiosClient.get(path, { params, signal })
  } catch (error) {
    if (error?.originalError?.code === 'ERR_CANCELED') {
      throw toAbortError()
    }
    throw new Error(error?.message || 'Không thể kết nối TrackAsia.')
  }

  const data = response.data?.data ?? response.data
  if (data.status && data.status !== 'OK' && data.status !== 'ZERO_RESULTS') {
    throw new Error(data.error_message || 'TrackAsia trả về lỗi.')
  }
  return data
}

export async function autocompletePlaces(input, { signal, size = 5 } = {}) {
  const data = await requestTrackAsia(
    '/v1/trackasia/place/autocomplete',
    {
      input,
      size,
    },
    signal,
  )
  return data.predictions ?? []
}

export async function getPlaceDetail(placeId, { signal } = {}) {
  const data = await requestTrackAsia(
    '/v1/trackasia/place/details',
    {
      place_id: placeId,
    },
    signal,
  )
  return data.result
}
