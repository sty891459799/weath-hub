<script setup>
import income from '../assets/showcase-1.png'
import events from '../assets/showcase-2.png'
import overview from '../assets/showcase-3.png'

const slides = [
  { src: income, alt: '达成你的被动收入目标，查看年度分红收入' },
  { src: events, alt: '不错过任何事件，关注评级、除息和分红日程' },
  { src: overview, alt: '一眼就够，掌握持仓和分红概况' },
]
</script>

<template>
  <aside aria-label="WealthHub 功能展示">
    <UCarousel v-slot="{ item }" :items="slides" :autoplay="{ delay: 5000 }" dots
      class="showcase-carousel" :ui="{ viewport: 'h-full', container: 'h-full', item: 'relative h-full', dots: 'bottom-6' }">
      <img :src="item.src" :alt="item.alt" :class="{ overview: item.src === overview }" />
    </UCarousel>
  </aside>
</template>

<style scoped>
aside { min-width: 0; position: relative; background: #43ddb0; }
.showcase-carousel { position: absolute; inset: 0; }
img {
  position: absolute;
  bottom: 0;
  width: 100%;
  height: 100%;
  object-fit: contain;
  object-position: center bottom;
}
/* 让裁剪比例相对原图计算，隐藏顶部残留的浅色条。 */
.overview {
  width: auto;
  height: auto;
  max-width: 100%;
  max-height: 100%;
  left: 50%;
  transform: translateX(-50%);
  clip-path: inset(2% 0 0);
}
</style>
