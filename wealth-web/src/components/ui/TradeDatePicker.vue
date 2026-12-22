<script setup>
import { computed, ref } from 'vue'
import { parseDate, today } from '@internationalized/date'
import {
  CalendarRoot, CalendarHeader, CalendarHeading, CalendarPrev, CalendarNext,
  CalendarGrid, CalendarGridHead, CalendarGridBody, CalendarGridRow,
  CalendarHeadCell, CalendarCell, CalendarCellTrigger,
  PopoverRoot, PopoverTrigger, PopoverPortal, PopoverContent,
} from 'reka-ui'

defineProps({ id: String, dark: Boolean })
const model = defineModel({ type: String, required: true })
const open = ref(false)
const selected = computed(() => model.value ? parseDate(model.value) : undefined)
function select(date) {
  model.value = date?.toString() ?? ''
  open.value = false
}
</script>

<template>
  <PopoverRoot v-model:open="open">
    <PopoverTrigger :id="id" class="trigger">
      <span :class="{ placeholder: !model }">{{ model || '请选择成交日期' }}</span>
      <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor"
        stroke-width="1.75" stroke-linecap="round" aria-hidden="true">
        <rect x="3" y="5" width="18" height="16" rx="3" />
        <path d="M7 3v4m10-4v4M3 10h18" />
      </svg>
    </PopoverTrigger>
    <PopoverPortal>
    <PopoverContent align="start"
      :side-offset="8" :collision-padding="12"
      :style="{ zIndex: 100, width: 'var(--reka-popover-trigger-width)', maxWidth: 'var(--reka-popover-content-available-width)' }">
      <div class="calendar-popover" :class="{ 'calendar-dark': dark }"
        :style="{ backgroundColor: dark ? '#151f30' : '#fff' }">
      <CalendarRoot v-slot="{ grid, weekDays }" :model-value="selected" locale="zh-CN"
        calendar-label="成交日期" prevent-deselect @update:model-value="select">
        <CalendarHeader class="calendar-header">
          <CalendarPrev class="nav-button" aria-label="上个月">‹</CalendarPrev>
          <CalendarHeading />
          <CalendarNext class="nav-button" aria-label="下个月">›</CalendarNext>
        </CalendarHeader>
        <CalendarGrid v-for="month in grid" :key="month.value.toString()" class="calendar-grid">
          <CalendarGridHead>
            <CalendarGridRow>
              <CalendarHeadCell v-for="day in weekDays" :key="day">{{ day }}</CalendarHeadCell>
            </CalendarGridRow>
          </CalendarGridHead>
          <CalendarGridBody>
            <CalendarGridRow v-for="(week, index) in month.rows" :key="index">
              <CalendarCell v-for="day in week" :key="day.toString()" :date="day">
                <CalendarCellTrigger class="day" :day="day" :month="month.value" />
              </CalendarCell>
            </CalendarGridRow>
          </CalendarGridBody>
        </CalendarGrid>
      </CalendarRoot>
      <div class="calendar-footer">
        <button type="button" class="nav-button" @click="select(undefined)">清除</button>
        <button type="button" class="nav-button" @click="select(today('Asia/Shanghai'))">今天</button>
      </div>
      </div>
    </PopoverContent>
    </PopoverPortal>
  </PopoverRoot>
</template>

<style scoped>
.trigger, .calendar-popover { border: 1px solid var(--line); color: var(--ink); border-radius: 9px; }
.trigger { display: flex; width: 100%; min-height: 43px; align-items: center; justify-content: space-between; padding: 0 12px; background: var(--bg); font: inherit; }
.placeholder { color: var(--trade-muted); }
.calendar-popover {
  --ink: #182438; --line: #d7e1ec; --trade-muted: #55667b;
  --trade-primary: #007b63; --trade-primary-ink: #fff;
  border: 1px solid var(--line); color: var(--ink); border-radius: 12px;
  padding: 12px; background: #fff; box-shadow: 0 8px 24px #0003; font-size: 14px;
}
.calendar-popover.calendar-dark {
  --ink: #edf4ff; --line: #334359; --trade-muted: #a2b0c4;
  --trade-primary: #2ad6af; --trade-primary-ink: #072a22;
  background: #151f30;
}
.calendar-header, .calendar-footer { display: flex; align-items: center; justify-content: space-between; }
.calendar-header { font-weight: 600; margin-bottom: 8px; }
.calendar-grid { width: 100%; table-layout: fixed; border-spacing: 2px; text-align: center; }
.calendar-grid th { font-size: 12px; font-weight: 500; color: var(--trade-muted); }
.day, .nav-button { border: 0; border-radius: 6px; background: transparent; color: inherit; font: inherit; }
.day { display: grid; place-items: center; width: 32px; max-width: 100%; height: 32px; margin-inline: auto; cursor: pointer; }
.nav-button { padding: 5px 10px; }
.day:hover, .nav-button:hover { background: var(--line); }
.day[data-outside-view] { opacity: .45; }
.day[data-selected] { background: var(--trade-primary); color: var(--trade-primary-ink); }
.calendar-footer { border-top: 1px solid var(--line); margin-top: 8px; padding-top: 6px; }
</style>
