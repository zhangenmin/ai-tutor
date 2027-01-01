<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import * as echarts from 'echarts'
import type { EChartsOption } from 'echarts'

type EChartsInstance = ReturnType<typeof echarts.init>

const props = withDefaults(defineProps<{ option: EChartsOption; height?: string }>(), {
  height: '300px',
})

const containerRef = ref<HTMLDivElement | null>(null)
const chart = shallowRef<EChartsInstance | null>(null)
let resizeObserver: ResizeObserver | null = null

function render() {
  if (!containerRef.value) {
    return
  }
  if (!chart.value) {
    chart.value = echarts.init(containerRef.value, undefined, { renderer: 'canvas' })
  }
  chart.value.setOption(props.option, true)
}

function handleResize() {
  chart.value?.resize()
}

onMounted(() => {
  render()
  if (typeof ResizeObserver !== 'undefined' && containerRef.value) {
    resizeObserver = new ResizeObserver(handleResize)
    resizeObserver.observe(containerRef.value)
  } else {
    window.addEventListener('resize', handleResize)
  }
})

watch(
  () => props.option,
  () => render(),
  { deep: true },
)

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  resizeObserver = null
  window.removeEventListener('resize', handleResize)
  chart.value?.dispose()
  chart.value = null
})
</script>

<template>
  <div ref="containerRef" class="base-chart" :style="{ height: props.height }" role="img" aria-label="数据图表"></div>
</template>

<style scoped>
.base-chart {
  width: 100%;
  min-height: 220px;
}
</style>
