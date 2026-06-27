import { axiosClient } from '../../../core/network/axiosClient'

export const rosterApi = {
  /**
   * Upload an Excel/CSV file containing the student roster for a specific booking.
   * @param {string} bookingId - The ID of the booking to import the roster for
   * @param {File} file - The file to upload
   * @returns {Promise<any>} Response with import summary
   */
  uploadRoster: async (bookingId, file) => {
    const formData = new FormData()
    formData.append('file', file)

    const response = await axiosClient.post(`/v1/bookings/${bookingId}/rosters/import`, formData, {
      headers: {
        'Content-Type': 'multipart/form-data',
      },
    })
    
    return response.data
  },
}
