export function DigiLockerLogo({ size = 36 }: { size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 36 36"
      fill="none"
      aria-label="DigiLocker"
      className="shrink-0"
    >
      <path
        fill="#4F46E5"
        d="M8,0h20a8,8 0 0,1 8,8v20a8,8 0 0,1 -8,8h-20a8,8 0 0,1 -8,-8v-20a8,8 0 0,1 8,-8z"
      />
      <path
        fill="#FFFFFF"
        d="M24.8,17.2c0,-0.2 0,-0.4 0,-0.6c0,-3.1 -2.5,-5.6 -5.6,-5.6c-2.4,0 -4.5,1.5 -5.3,3.7c-0.3,-0.1 -0.6,-0.1 -0.9,-0.1c-2.2,0 -4,1.8 -4,4c0,0.2 0,0.4 0.1,0.6C7.8,19.7 7,21 7,22.5C7,24.4 8.6,26 10.5,26h14.2c2.4,0 4.3,-1.9 4.3,-4.3C29,19.4 27.1,17.4 24.8,17.2z"
      />
      <path
        fill="#4F46E5"
        d="M16.2,18.2v-1a1.8,1.8 0 0,1 3.6,0v1h0.7a0.7,0.7 0 0,1 0.7,0.7v3.9a0.7,0.7 0 0,1 -0.7,0.7h-5a0.7,0.7 0 0,1 -0.7,-0.7v-3.9a0.7,0.7 0 0,1 0.7,-0.7h0.7zM17.2,18.2h1.6v-1a0.8,0.8 0 0,0 -1.6,0v1z"
      />
    </svg>
  )
}

export function GoogleLogo({ size = 20 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" aria-hidden="true" className="shrink-0">
      <path
        fill="#4285F4"
        d="M23.52,12.27c0,-0.85 -0.08,-1.68 -0.22,-2.48H12v4.69h6.46c-0.28,1.5 -1.12,2.77 -2.39,3.62v3.01h3.87c2.26,-2.08 3.58,-5.15 3.58,-8.84z"
      />
      <path
        fill="#34A853"
        d="M12,24c3.24,0 5.95,-1.07 7.94,-2.9l-3.87,-3.01c-1.07,0.72 -2.45,1.15 -4.07,1.15 -3.13,0 -5.78,-2.11 -6.73,-4.96H1.27v3.11C3.25,21.31 7.31,24 12,24z"
      />
      <path
        fill="#FBBC05"
        d="M5.27,14.28c-0.24,-0.72 -0.38,-1.49 -0.38,-2.28s0.14,-1.56 0.38,-2.28V6.61H1.27C0.46,8.23 0,10.06 0,12s0.46,3.77 1.27,5.39l4,-3.11z"
      />
      <path
        fill="#EA4335"
        d="M12,4.76c1.76,0 3.34,0.61 4.59,1.8l3.44,-3.44C17.95,1.19 15.24,0 12,0 7.31,0 3.25,2.69 1.27,6.61l4,3.11c0.95,-2.85 3.6,-4.96 6.73,-4.96z"
      />
    </svg>
  )
}

export function LokMitraBannerLogo({
  isDark,
  height = 34,
  className = '',
}: {
  isDark: boolean
  height?: number
  className?: string
}) {
  return (
    <img
      src={isDark ? '/assets/lokmitra_banner_logo_on_dark.png' : '/assets/lokmitra_banner_logo.png'}
      alt="LokMitra"
      style={{ height: `${height}px` }}
      className={`h-auto max-w-[56vw] w-auto object-contain select-none ${className}`}
    />
  )
}
