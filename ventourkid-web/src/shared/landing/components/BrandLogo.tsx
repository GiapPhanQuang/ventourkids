import { BRAND_MARK_SRC } from '../../branding/brandAssets'

function BrandLogo({ light = false }: { light?: boolean }) {
  return (
    <div className="flex items-center gap-2">
      <img className="size-9 rounded-full object-contain" src={BRAND_MARK_SRC} alt="" aria-hidden="true" />
      <span className={`text-[22px] font-semibold ${light ? 'text-white' : 'text-neutral-950'}`}>
        VentourKids
      </span>
    </div>
  )
}

export default BrandLogo
