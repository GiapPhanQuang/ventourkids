function vehicleLabel(vehicles, vehicleId) {
  const vehicle = (vehicles || []).find((row) => row.id === vehicleId)
  if (!vehicle) return vehicleId
  return vehicle.externalLabel || vehicle.plateNumber || vehicle.vehicleType || vehicleId
}

export function actualHeadcountRowsFromConfig(config, vehicles) {
  const confirmations = config?.confirmations && typeof config.confirmations === 'object'
    ? Object.entries(config.confirmations)
    : []
  return confirmations.map(([vehicleId, row]) => ({
    operationVehicleId: vehicleId,
    vehicleLabel: vehicleLabel(vehicles, vehicleId),
    studentCount: row?.studentCount,
    teacherCount: row?.teacherCount,
    parentCount: row?.parentCount,
    totalCount: row?.totalCount,
    photoUrl: row?.photoUrl,
    submittedAt: row?.submittedAt,
  }))
}

export function actualHeadcountRowsFromPlan(plan) {
  const vehicles = plan?.vehicles || []
  const rows = []
  for (const item of plan?.planItems || []) {
    if (item?.itemKind !== 'ACTUAL_HEADCOUNT') continue
    const config = item.actualHeadcountConfig || item.config || {}
    rows.push(...actualHeadcountRowsFromConfig(config, vehicles))
  }
  return rows
}

function mergeEvidenceRows(...lists) {
  const byVehicle = new Map()
  for (const list of lists) {
    for (const row of list || []) {
      const key = String(row.operationVehicleId || row.vehicleLabel || JSON.stringify(row))
      const prev = byVehicle.get(key) || {}
      byVehicle.set(key, {
        ...prev,
        ...row,
        vehicleLabel: row.vehicleLabel || prev.vehicleLabel || row.operationVehicleId,
        photoUrl: row.photoUrl || prev.photoUrl,
      })
    }
  }
  return [...byVehicle.values()]
}

export function ActualHeadcountEvidence({
  rows,
  config,
  vehicles,
  plan,
  extraRows,
  emptyMessage,
  hideWhenEmpty,
}) {
  const merged = mergeEvidenceRows(
    extraRows,
    rows,
    actualHeadcountRowsFromPlan(plan),
    actualHeadcountRowsFromConfig(config, vehicles),
  )
  if (merged.length === 0) {
    if (hideWhenEmpty) return null
    return (
      <div className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs leading-relaxed text-amber-900">
        {emptyMessage
          || 'Chưa có xe nào gửi sĩ số thực tế. HDV chụp ảnh giấy xác nhận (chữ ký HDV + giáo viên) trên app và gửi về vận hành để tính tiền.'}
      </div>
    )
  }
  return (
    <div className="space-y-2">
      <p className="text-xs font-semibold text-slate-700">Bằng chứng sĩ số ngày đi</p>
      <p className="text-xs leading-relaxed text-slate-500">
        Ảnh giấy xác nhận có chữ ký HDV và giáo viên phụ trách xe — dùng khi chốt quyết toán.
      </p>
      {merged.map((row) => (
        <div
          key={row.operationVehicleId || row.vehicleLabel}
          className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-700"
        >
          <p className="font-medium">{row.vehicleLabel || row.operationVehicleId || 'Xe'}</p>
          <p className="mt-0.5 tabular-nums">
            HS {row.studentCount ?? '—'} · GV {row.teacherCount ?? '—'} · PH {row.parentCount ?? '—'}
            {row.totalCount != null ? ` · Tổng ${row.totalCount}` : ''}
          </p>
          {row.photoUrl ? (
            <a
              href={row.photoUrl}
              target="_blank"
              rel="noreferrer"
              className="mt-2 block"
            >
              <img
                src={row.photoUrl}
                alt={`Giấy xác nhận sĩ số ${row.vehicleLabel || ''}`.trim()}
                className="max-h-56 w-full rounded-md border border-slate-200 object-contain bg-slate-50"
              />
              <span className="mt-1 inline-block text-sky-700 underline">Mở ảnh gốc</span>
            </a>
          ) : (
            <p className="mt-1 text-slate-400">Chưa có ảnh giấy xác nhận</p>
          )}
        </div>
      ))}
    </div>
  )
}
