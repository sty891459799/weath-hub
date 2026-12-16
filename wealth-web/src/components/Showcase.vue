<script setup>
import { ElCarousel, ElCarouselItem } from 'element-plus'
import 'element-plus/es/components/carousel/style/css'
import 'element-plus/es/components/carousel-item/style/css'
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
    <ElCarousel height="100%" :interval="5000" trigger="click" arrow="never">
      <ElCarouselItem v-for="slide in slides" :key="slide.src">
        <img :src="slide.src" :alt="slide.alt" :class="{ overview: slide.src === overview }" />
      </ElCarouselItem>
    </ElCarousel>
  </aside>
</template>

<style scoped>
aside { min-width: 0; position: relative; background: #43ddb0; }
.el-carousel { position: absolute; inset: 0; }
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
aside :deep(.el-carousel__indicators) { left: 10%; transform: none; bottom: 6%; }
aside :deep(.el-carousel__button) { background: #073d32; border-radius: 6px; height: 4px; width: 24px; }
aside :deep(.is-active .el-carousel__button) { width: 42px; }
</style>
