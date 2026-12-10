<script setup lang="ts">
import type { ECharts, EChartsOption } from 'echarts';
import * as echarts from 'echarts';
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';

interface RowData {
  [key: string]: unknown;
}

interface ChartSpec {
  type?: string;
  x?: string;
  y?: string[];
  title?: string;
}

const props = defineProps<{
  chart: Record<string, unknown>;
  rows: RowData[];
}>();

const chartRef = ref<HTMLDivElement | null>(null);
let instance: ECharts | null = null;

const spec = computed<ChartSpec>(() => props.chart as ChartSpec);
const chartType = computed<'bar' | 'line' | 'pie' | null>(() => {
  const type = spec.value.type;
  return type === 'line' || type === 'pie' || type === 'bar' ? type : null;
});
const xKey = computed(() => {
  if (spec.value.x) {
    return spec.value.x;
  }
  return props.rows.length ? Object.keys(props.rows[0])[0] : '';
});
const yKeys = computed(() => {
  if (spec.value.y && spec.value.y.length) {
    return spec.value.y;
  }
  if (!props.rows.length) {
    return [];
  }
  return Object.keys(props.rows[0]).filter((key) => {
    if (key === xKey.value) {
      return false;
    }
    return props.rows.some((row) => row[key] != null && typeof row[key] === 'number');
  });
});

function option(): EChartsOption {
  const rows = props.rows;
  const x = xKey.value;
  const y = yKeys.value;
  if (chartType.value === 'pie') {
    const valueKey = y[0];
    return {
      title: { text: spec.value.title || '结果分布', left: 'center' },
      tooltip: { trigger: 'item' },
      legend: { bottom: 0 },
      series: [{
        type: 'pie',
        radius: '60%',
        data: rows.map((row) => ({
          name: String(row[x] ?? ''),
          value: Number(row[valueKey] ?? 0),
        })),
      }],
    };
  }
  return {
    title: { text: spec.value.title || '结果', left: 'center' },
    tooltip: { trigger: 'axis' },
    legend: { bottom: 0 },
    grid: { left: 50, right: 24, top: 50, bottom: 50 },
    xAxis: { type: 'category', data: rows.map((row) => String(row[x] ?? '')) },
    yAxis: { type: 'value' },
    series: y.map((key) => ({
      name: key,
      type: chartType.value === 'line' ? 'line' : 'bar',
      data: rows.map((row) => Number(row[key] ?? 0)),
    })),
  };
}

function render(): void {
  if (!chartRef.value || !props.rows.length || !chartType.value || !xKey.value
      || !yKeys.value.length) {
    return;
  }
  if (!instance) {
    instance = echarts.init(chartRef.value);
  }
  instance.setOption(option(), true);
}

function resize(): void {
  instance?.resize();
}

onMounted(() => {
  render();
  window.addEventListener('resize', resize);
});

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize);
  instance?.dispose();
  instance = null;
});

watch(() => [props.chart, props.rows], render, { deep: true });
</script>

<template>
  <div ref="chartRef" class="chart" />
</template>

<style scoped>
.chart {
  width: 100%;
  height: 320px;
}
</style>
