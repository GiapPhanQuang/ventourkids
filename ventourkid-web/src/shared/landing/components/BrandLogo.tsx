import { Compass } from 'lucide-react'

function BrandLogo({ light = false }: { light?: boolean }) {
  return (
    <div className="flex items-center gap-2">
      <span
        className={`grid size-9 place-items-center rounded-full border-2 ${
          light ? 'border-white text-white' : 'border-neutral-950 text-neutral-950'
        }`}
      >
        <Compass size={22} strokeWidth={2.5} />
      </span>
      <span className={`text-[22px] font-semibold ${light ? 'text-white' : 'text-neutral-950'}`}>
        VentourKids
      </span>
    </div>
  )
}

export default BrandLogo
