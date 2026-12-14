<template>
  <div class="backdrop" aria-hidden="true">
    <svg viewBox="0 0 1440 400" preserveAspectRatio="none">
      <defs>
        <linearGradient id="mint" x2="0" y2="1">
          <stop stop-color="#10cd98" stop-opacity=".26" />
          <stop offset="1" stop-color="#6ceac8" stop-opacity=".03" />
        </linearGradient>
        <path id="trend" d="M-20 270 Q25 260 72 232 T160 225 T254 216 T358 230 T468 257 T600 283 T740 279 T888 245 T1000 247 T1120 201 T1220 160 T1330 108 T1480 22"/>
      </defs>
      <g fill="none" stroke="#35cbb0" vector-effect="non-scaling-stroke">
        <path d="M-20 200 C160 100 250 350 510 287 S790 380 1020 250 S1250 230 1470 80" opacity=".48"/>
        <path d="M-20 302 Q110 310 242 255 T510 310 T850 290 T1170 228 T1470 180" />
      </g>
      <g class="wave">
        <path fill="url(#mint)" d="M-20 270 Q25 260 72 232 T160 225 T254 216 T358 230 T468 257 T600 283 T740 279 T888 245 T1000 247 T1120 201 T1220 160 T1330 108 T1480 22 V420 H-20Z"/>
        <use href="#trend" fill="none" stroke="#1fc99a" stroke-width="1.6" vector-effect="non-scaling-stroke"/>
        <g v-for="([x,y], i) in [[160,225],[468,257],[888,245],[1120,201],[1330,108]]" :key="x" :transform="'translate(' + x + ' ' + y + ')'">
          <circle class="halo" r="12" fill="#18d8a3" :style="{ animationDelay: -i + 's' }"/>
          <circle r="4.5" fill="#0db88b" stroke="white" stroke-width="2"/>
        </g>
      </g>
    </svg>
  </div>
</template>

<style scoped>
.backdrop {
  position: absolute;
  inset: 0;
  z-index: -1;
  overflow: hidden;
  pointer-events: none;
  background: radial-gradient(ellipse 54% 64% at 100% 95%, #bdf8e7, transparent),
              radial-gradient(ellipse 48% 60% at 0 98%, #cff9e8, transparent),
              radial-gradient(ellipse 48% 48% at 82% 0%, #edfafb, transparent), white;
}
.backdrop::before {
  content: '';
  position: absolute;
  inset: 0;
  background-image: linear-gradient(#12948017 1px, transparent 1px),
                    linear-gradient(90deg, #12948017 1px, transparent 1px);
  background-size: 52px 52px;
  mask-image: linear-gradient(transparent 45%, black);
}
svg { position: absolute; bottom: 0; width: 100%; height: 44%; }
.halo { opacity: .22; }
@media (max-width: 800px), (max-height: 650px) {
  svg { height: 24%; width: 175%; right: 0; }
}
@media (max-height: 650px) { svg { height: 12%; } }
@media (prefers-reduced-motion: no-preference) {
  .wave { animation: drift 10s ease-in-out infinite alternate; }
  .halo { animation: pulse 5s ease-in-out infinite alternate; }
}
@keyframes drift { to { transform: translate(-12px, -10px); } }
@keyframes pulse { to { opacity: .06; r: 18px; } }
</style>
