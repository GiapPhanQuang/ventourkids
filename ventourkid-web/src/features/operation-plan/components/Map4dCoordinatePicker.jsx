import { useEffect, useState } from 'react'
import { Search } from 'lucide-react'

import { autocompletePlaces, getPlaceDetail } from '../../destination/api/map4dApi'

/** Ô tìm địa điểm Map4D → chọn 1 gợi ý để lấy lat/long. Mẫu theo DestinationDetailPage.jsx. */
function Map4dCoordinatePicker({ onPick }) {
  const [query, setQuery] = useState('')
  const [suggestions, setSuggestions] = useState([])
  const [loading, setLoading] = useState(false)

  useEffect(() => {
    const keyword = query.trim()
    if (keyword.length < 3) {
      return undefined
    }
    const controller = new AbortController()
    const timer = window.setTimeout(() => {
      setLoading(true)
      autocompletePlaces(keyword, { signal: controller.signal })
        .then(setSuggestions)
        .catch((err) => {
          if (err.name !== 'AbortError') setSuggestions([])
        })
        .finally(() => {
          if (!controller.signal.aborted) setLoading(false)
        })
    }, 350)
    return () => {
      window.clearTimeout(timer)
      controller.abort()
    }
  }, [query])

  // Query quá ngắn: không xoá suggestions bằng setState trong effect (React Compiler cấm setState
  // đồng bộ trong effect) — thay bằng giá trị dẫn xuất lúc render để không hiện gợi ý cũ.
  const visibleSuggestions = query.trim().length < 3 ? [] : suggestions

  const handlePick = async (prediction) => {
    try {
      const detail = await getPlaceDetail(prediction.place_id)
      const location = detail?.geometry?.location || {}
      if (location.lat != null && location.lng != null) {
        onPick({ latitude: Number(location.lat), longitude: Number(location.lng) })
      }
    } catch {
      // im lặng — người dùng có thể thử gợi ý khác hoặc nhập tay
    } finally {
      setQuery('')
      setSuggestions([])
    }
  }

  return (
    <div className="relative">
      <div className="flex items-center gap-1.5 rounded-lg border border-neutral-300 px-2.5 py-1.5">
        <Search size={13} className="text-neutral-400" />
        <input
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Tìm địa điểm để lấy toạ độ..."
          className="w-full text-xs outline-none"
        />
      </div>
      {visibleSuggestions.length > 0 && (
        <ul className="absolute z-10 mt-1 max-h-56 w-full overflow-auto rounded-lg border border-neutral-200 bg-white shadow-lg">
          {visibleSuggestions.map((s) => (
            <li key={s.place_id}>
              <button
                type="button"
                onClick={() => handlePick(s)}
                className="block w-full px-3 py-2 text-left text-xs hover:bg-neutral-50"
              >
                <p className="font-medium text-neutral-900">{s.structured_formatting?.main_text || s.description}</p>
                <p className="text-neutral-500">{s.structured_formatting?.secondary_text}</p>
              </button>
            </li>
          ))}
        </ul>
      )}
      {loading && <p className="mt-1 text-xs text-neutral-400">Đang tìm...</p>}
    </div>
  )
}

export default Map4dCoordinatePicker
