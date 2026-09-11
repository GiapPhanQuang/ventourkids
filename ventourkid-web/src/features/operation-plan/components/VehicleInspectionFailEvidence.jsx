const CHECK_LABELS = {
  camera: 'Camera giám sát',
  antiForgetAlarm: 'Cảnh báo chống bỏ quên',
  seatBelts: 'Dây đai & ghế ngồi',
  vehicleManager: 'Người quản lý xe',
  safeCapacity: 'Sĩ số trong sức chứa',
}

function vehicleLabel(vehicles, vehicleId) {
  if (!vehicleId || vehicleId === 'ALL') return 'Tất cả xe'
  const vehicle = (vehicles || []).find((row) => row.id === vehicleId)
  if (!vehicle) return vehicleId
  return vehicle.externalLabel || vehicle.plateNumber || vehicle.vehicleType || vehicleId
}

function checkLabel(key) {
  return CHECK_LABELS[key] || key
}

function failureRowsFromConfig(config, vehicles) {
  const failures = config?.failures && typeof config.failures === 'object'
    ? Object.entries(config.failures)
    : []
  return failures.map(([vehicleId, row]) => ({
    operationVehicleId: vehicleId,
    vehicleLabel: vehicleLabel(vehicles, vehicleId),
    reason: row?.reason,
    failedAt: row?.failedAt,
    awaitingReplacement: row?.awaitingReplacement === true,
    failedCheckKeys: Object.entries(row?.checks || {})
      .filter(([, ok]) => ok === false)
      .map(([key]) => key),
    evidencePhotos: Array.isArray(row?.evidencePhotos) ? row.evidencePhotos : [],
  }))
}

function failureRowsFromPlan(plan) {
  const vehicles = plan?.vehicles || []
  const rows = []
  for (const item of plan?.planItems || plan?.items || []) {
    if (item?.itemKind !== 'VEHICLE_INSPECTION') continue
    const config = item.vehicleInspectionConfig || item.config || {}
    rows.push(...failureRowsFromConfig(config, vehicles))
  }
  return rows
}

export function VehicleInspectionFailEvidence({
  config,
  vehicles,
  plan,
  emptyMessage,
  hideWhenEmpty,
}) {
  const rows = [
    ...failureRowsFromPlan(plan),
    ...failureRowsFromConfig(config, vehicles),
  ]
  // Dedupe by vehicle key (plan-wide + item config may overlap)
  const byVehicle = new Map()
  for (const row of rows) {
    byVehicle.set(String(row.operationVehicleId), row)
  }
  const merged = [...byVehicle.values()]

  if (merged.length === 0) {
    if (hideWhenEmpty) return null
    return (
      <div className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs leading-relaxed text-amber-900">
        {emptyMessage || 'Chưa có biên bản xe không đạt.'}
      </div>
    )
  }

  return (
    <div className="space-y-2">
      <p className="text-xs font-semibold text-red-800">Bằng chứng kiểm tra xe không đạt</p>
      <p className="text-xs leading-relaxed text-slate-500">
        Ảnh giáo viên chụp tại hiện trường cho từng hạng mục lỗi — vận hành và nhà trường cùng xem được.
      </p>
      {merged.map((row) => (
        <div
          key={row.operationVehicleId || row.vehicleLabel}
          className="rounded-lg border border-red-200 bg-red-50/40 px-3 py-2 text-xs text-slate-700"
        >
          <p className="font-medium text-red-900">{row.vehicleLabel || row.operationVehicleId || 'Xe'}</p>
          {row.reason ? <p className="mt-0.5 text-slate-700">Lý do: {row.reason}</p> : null}
          {row.failedCheckKeys?.length ? (
            <p className="mt-0.5 text-slate-600">
              Hạng mục lỗi: {row.failedCheckKeys.map(checkLabel).join(', ')}
            </p>
          ) : null}
          {row.awaitingReplacement ? (
            <p className="mt-1 font-medium text-amber-800">Đang chờ đổi xe thay thế</p>
          ) : null}
          {(row.evidencePhotos || []).length === 0 ? (
            <p className="mt-2 text-slate-400">Chưa có ảnh bằng chứng</p>
          ) : (
            <div className="mt-2 grid gap-2 sm:grid-cols-2">
              {row.evidencePhotos.map((photo) => {
                const key = photo.checkKey || photo.documentId
                const url = photo.photoUrl
                return (
                  <div key={key} className="rounded-md border border-slate-200 bg-white p-2">
                    <p className="mb-1 font-medium text-slate-700">{checkLabel(photo.checkKey)}</p>
                    {url ? (
                      <a href={url} target="_blank" rel="noreferrer" className="block">
                        <img
                          src={url}
                          alt={`Bằng chứng ${checkLabel(photo.checkKey)}`}
                          className="max-h-48 w-full rounded border border-slate-100 object-contain bg-slate-50"
                        />
                        <span className="mt-1 inline-block text-sky-700 underline">Mở ảnh gốc</span>
                      </a>
                    ) : (
                      <p className="text-slate-400">Không tải được ảnh</p>
                    )}
                  </div>
                )
              })}
            </div>
          )}
        </div>
      ))}
    </div>
  )
}
