<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import type { EChartsOption } from 'echarts'
import {
  ArrowRight,
  CircleCheck,
  Clock,
  EditPen,
  MagicStick,
  Notebook,
  TrendCharts,
  User,
} from '@element-plus/icons-vue'
import BaseChart from '@/components/BaseChart.vue'
import { getHealth } from '@/api/health'
import { useUserStore } from '@/stores/user'

type HealthState = 'checking' | 'up' | 'offline'

const router = useRouter()
const userStore = useUserStore()
const healthState = ref<HealthState>('checking')
const healthVersion = ref('')

const now = new Date()
const greeting = computed(() => {
  const hour = now.getHours()
  if (hour < 6) return '夜深了'
  if (hour < 12) return '上午好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})
const todayLabel = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: 'long',
  day: 'numeric',
  weekday: 'long',
}).format(now)

const healthLabel = computed(() => {
  if (healthState.value === 'checking') return '正在连接后端服务…'
  if (healthState.value === 'up') return `后端服务正常${healthVersion.value ? ' · v' + healthVersion.value : ''}`
  return '演示模式 · 后端未连接'
})

interface StatCard {
  label: string
  value: string
  unit: string
  trend: string
  trendType: 'up' | 'down' | 'neutral'
  hint: string
  icon: typeof User
  tone: 'indigo' | 'emerald' | 'amber' | 'rose'
}

const stats: StatCard[] = [
  {
    label: '在读学生',
    value: '12',
    unit: '人',
    trend: '+2 本月新增',
    trendType: 'up',
    hint: '覆盖 3 个年级',
    icon: User,
    tone: 'indigo',
  },
  {
    label: '本周学习时长',
    value: '26.5',
    unit: '小时',
    trend: '+12.8% 环比',
    trendType: 'up',
    hint: '人均每日约 38 分钟',
    icon: Clock,
    tone: 'emerald',
  },
  {
    label: '待批改作业',
    value: '8',
    unit: '份',
    trend: '3 份为今日提交',
    trendType: 'neutral',
    hint: '平均批改用时 1.2 分钟',
    icon: EditPen,
    tone: 'amber',
  },
  {
    label: '本周新增错题',
    value: '34',
    unit: '道',
    trend: '-9.5% 环比',
    trendType: 'down',
    hint: '已复习巩固 21 道',
    icon: Notebook,
    tone: 'rose',
  },
]

const studyTrendOption: EChartsOption = {
  color: ['#6366f1', '#f59e0b'],
  tooltip: {
    trigger: 'axis',
    backgroundColor: 'rgba(15, 23, 42, 0.9)',
    borderWidth: 0,
    textStyle: { color: '#f8fafc', fontSize: 12 },
    axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(99, 102, 241, 0.06)' } },
  },
  legend: {
    top: 0,
    right: 0,
    itemWidth: 10,
    itemHeight: 10,
    icon: 'circle',
    textStyle: { color: '#64748b', fontSize: 12 },
  },
  grid: { top: 38, right: 12, bottom: 6, left: 4, containLabel: true },
  xAxis: {
    type: 'category',
    data: ['周一', '周二', '周三', '周四', '周五', '周六', '周日'],
    axisLine: { lineStyle: { color: '#e2e8f0' } },
    axisTick: { show: false },
    axisLabel: { color: '#94a3b8', fontSize: 12 },
  },
  yAxis: [
    {
      type: 'value',
      splitLine: { lineStyle: { color: '#eef2f7', type: 'dashed' } },
      axisLabel: { color: '#94a3b8', fontSize: 12, formatter: '{value}h' },
    },
    {
      type: 'value',
      max: 100,
      splitLine: { show: false },
      axisLabel: { color: '#94a3b8', fontSize: 12, formatter: '{value}%' },
    },
  ],
  series: [
    {
      name: '学习时长 (h)',
      type: 'bar',
      barWidth: 22,
      data: [3.2, 4.1, 3.6, 4.8, 3.9, 4.6, 2.3],
      itemStyle: {
        borderRadius: [8, 8, 0, 0],
        color: {
          type: 'linear',
          x: 0,
          y: 0,
          x2: 0,
          y2: 1,
          colorStops: [
            { offset: 0, color: '#818cf8' },
            { offset: 1, color: '#e0e7ff' },
          ],
        },
      },
    },
    {
      name: '作业完成率',
      type: 'line',
      yAxisIndex: 1,
      smooth: true,
      symbol: 'circle',
      symbolSize: 7,
      data: [82, 88, 85, 92, 90, 95, 86],
      lineStyle: { width: 3, color: '#f59e0b' },
      itemStyle: { color: '#f59e0b', borderColor: '#ffffff', borderWidth: 2 },
      areaStyle: {
        color: {
          type: 'linear',
          x: 0,
          y: 0,
          x2: 0,
          y2: 1,
          colorStops: [
            { offset: 0, color: 'rgba(245, 158, 11, 0.18)' },
            { offset: 1, color: 'rgba(245, 158, 11, 0)' },
          ],
        },
      },
    },
  ],
}

const masteryOption: EChartsOption = {
  tooltip: {
    trigger: 'item',
    backgroundColor: 'rgba(15, 23, 42, 0.9)',
    borderWidth: 0,
    textStyle: { color: '#f8fafc', fontSize: 12 },
  },
  radar: {
    center: ['50%', '54%'],
    radius: '66%',
    splitNumber: 4,
    indicator: [
      { name: '语文', max: 100 },
      { name: '数学', max: 100 },
      { name: '英语', max: 100 },
      { name: '物理', max: 100 },
      { name: '化学', max: 100 },
      { name: '生物', max: 100 },
    ],
    axisName: { color: '#475569', fontSize: 12, fontWeight: 500 },
    splitArea: { areaStyle: { color: ['#fafbff', '#f2f5ff'] } },
    splitLine: { lineStyle: { color: '#e2e8f0' } },
    axisLine: { lineStyle: { color: '#e2e8f0' } },
  },
  series: [
    {
      type: 'radar',
      symbol: 'circle',
      symbolSize: 6,
      lineStyle: { width: 2.5, color: '#4f46e5' },
      itemStyle: { color: '#4f46e5', borderColor: '#ffffff', borderWidth: 2 },
      areaStyle: { color: 'rgba(99, 102, 241, 0.22)' },
      data: [
        {
          value: [86, 92, 78, 74, 68, 82],
          name: '班级平均掌握度',
        },
      ],
    },
  ],
}

interface StudentRow {
  name: string
  grade: string
  focus: string
  progress: number
  lastActive: string
}

const studentRows: StudentRow[] = [
  { name: '林小满', grade: '初一', focus: '有理数与整式', progress: 86, lastActive: '10 分钟前' },
  { name: '陈子轩', grade: '初二', focus: '一次函数', progress: 74, lastActive: '1 小时前' },
  { name: '王雨桐', grade: '初一', focus: '英语阅读理解', progress: 91, lastActive: '2 小时前' },
  { name: '张浩然', grade: '初三', focus: '二次方程与应用', progress: 63, lastActive: '昨天' },
  { name: '李思琪', grade: '初二', focus: '物理力学基础', progress: 79, lastActive: '昨天' },
]

interface ActivityItem {
  time: string
  title: string
  detail: string
  tone: 'indigo' | 'emerald' | 'amber' | 'rose'
}

const activities: ActivityItem[] = [
  {
    time: '09:42',
    title: '林小满完成了「有理数混合运算」练习',
    detail: '20 题 · 正确率 90% · 用时 18 分钟',
    tone: 'indigo',
  },
  {
    time: '09:15',
    title: 'AI 已生成 3 份个性化巩固练习',
    detail: '根据本周错题薄弱点自动组卷，等待老师确认',
    tone: 'emerald',
  },
  {
    time: '08:50',
    title: '王雨桐提交了英语阅读作业',
    detail: '2 篇阅读理解 · 待批改',
    tone: 'amber',
  },
  {
    time: '08:20',
    title: '张浩然复习了 6 道错题',
    detail: '二次函数与几何综合 · 掌握度提升至 63%',
    tone: 'rose',
  },
]

onMounted(async () => {
  try {
    const health = await getHealth()
    healthState.value = health.status === 'UP' ? 'up' : 'offline'
    healthVersion.value = health.version
  } catch {
    healthState.value = 'offline'
  }
})
</script>

<template>
  <div class="dashboard">
    <!-- 欢迎区 -->
    <section class="hero">
      <div class="hero-content">
        <span class="hero-eyebrow">
          <span class="pulse-dot" :class="healthState" aria-hidden="true"></span>
          {{ healthLabel }}
        </span>
        <h2>{{ greeting }}，{{ userStore.displayName }} 👋</h2>
        <p>
          今天有 8 份作业待批改、3 份巩固练习待确认。先看看孩子们这一周的学习进展吧。
        </p>
        <div class="hero-actions">
          <el-button type="primary" size="large" @click="router.push('/learning-report')">
            查看学习报告
            <el-icon class="el-icon--right"><ArrowRight /></el-icon>
          </el-button>
          <el-button size="large" @click="router.push('/ai-question')">
            <el-icon class="el-icon--left"><MagicStick /></el-icon>
            题库管理
          </el-button>
        </div>
      </div>
      <div class="hero-visual" aria-hidden="true">
        <div class="visual-card visual-a">
          <span class="visual-label">本周学习时长</span>
          <strong>26.5<small>h</small></strong>
          <span class="visual-trend"><TrendCharts /> 环比 +12.8%</span>
        </div>
        <div class="visual-card visual-b">
          <span class="visual-icon"><CircleCheck /></span>
          <div>
            <strong>92%</strong>
            <small>作业按时提交率</small>
          </div>
        </div>
        <div class="visual-orb orb-one"></div>
        <div class="visual-orb orb-two"></div>
      </div>
    </section>

    <!-- 统计卡片 -->
    <section class="stats-grid" aria-label="核心指标">
      <article v-for="item in stats" :key="item.label" class="stat-card" :class="`tone-${item.tone}`">
        <div class="stat-head">
          <span class="stat-label">{{ item.label }}</span>
          <span class="stat-icon"><el-icon :size="20"><component :is="item.icon" /></el-icon></span>
        </div>
        <div class="stat-value">
          {{ item.value }}<small>{{ item.unit }}</small>
        </div>
        <div class="stat-foot">
          <span class="stat-trend" :class="item.trendType">{{ item.trend }}</span>
          <span class="stat-hint">{{ item.hint }}</span>
        </div>
      </article>
    </section>

    <!-- 图表区 -->
    <section class="charts-grid">
      <article class="panel chart-panel">
        <header class="panel-head">
          <div>
            <h3>近 7 天学习趋势</h3>
            <p>班级学习时长与作业完成率（演示数据）</p>
          </div>
          <span class="panel-badge">演示数据</span>
        </header>
        <BaseChart :option="studyTrendOption" height="300px" />
      </article>

      <article class="panel chart-panel">
        <header class="panel-head">
          <div>
            <h3>学科掌握度</h3>
            <p>各学科平均掌握度评估（演示数据）</p>
          </div>
          <span class="panel-badge">演示数据</span>
        </header>
        <BaseChart :option="masteryOption" height="300px" />
      </article>
    </section>

    <!-- 学生概览 + 动态 -->
    <section class="bottom-grid">
      <article class="panel">
        <header class="panel-head">
          <div>
            <h3>学生学习概览</h3>
            <p>学习进度与最近活跃情况（演示数据）</p>
          </div>
          <el-button text type="primary" @click="router.push('/students')">
            全部学生
            <el-icon class="el-icon--right"><ArrowRight /></el-icon>
          </el-button>
        </header>
        <div class="table-scroll">
          <el-table :data="studentRows" class="student-table" :show-header="true">
            <el-table-column label="学生" min-width="150">
            <template #default="{ row }">
              <div class="student-cell">
                <span class="student-avatar">{{ row.name.slice(0, 1) }}</span>
                <div>
                  <strong>{{ row.name }}</strong>
                  <small>{{ row.grade }}</small>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column prop="focus" label="当前学习重点" min-width="150" />
          <el-table-column label="学习进度" min-width="180">
            <template #default="{ row }">
              <div class="progress-cell">
                <el-progress
                  :percentage="row.progress"
                  :stroke-width="8"
                  :show-text="false"
                  :color="row.progress >= 85 ? '#10b981' : row.progress >= 70 ? '#4f46e5' : '#f59e0b'"
                />
                <span>{{ row.progress }}%</span>
              </div>
            </template>
          </el-table-column>
            <el-table-column prop="lastActive" label="最近活跃" min-width="100" />
          </el-table>
        </div>
      </article>

      <article class="panel activity-panel">
        <header class="panel-head">
          <div>
            <h3>今日学习动态</h3>
            <p>课堂与作业动态（演示数据）</p>
          </div>
        </header>
        <ul class="activity-list">
          <li v-for="item in activities" :key="item.time">
            <span class="activity-dot" :class="`tone-${item.tone}`" aria-hidden="true"></span>
            <div class="activity-body">
              <div class="activity-meta">
                <span class="activity-time">{{ item.time }}</span>
              </div>
              <strong>{{ item.title }}</strong>
              <p>{{ item.detail }}</p>
            </div>
          </li>
        </ul>
      </article>
    </section>
  </div>
</template>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

/* ============ Hero ============ */
.hero {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(280px, 1fr);
  gap: 24px;
  align-items: center;
  padding: 32px 34px;
  overflow: hidden;
  background:
    radial-gradient(900px 320px at 100% 0%, rgba(139, 92, 246, 0.14), transparent 62%),
    radial-gradient(640px 280px at 82% 100%, rgba(251, 191, 36, 0.16), transparent 68%),
    linear-gradient(135deg, #ffffff 0%, #f7f8ff 100%);
  border: 1px solid var(--line);
  border-radius: 24px;
  box-shadow: var(--shadow-card);
}

.hero-content {
  position: relative;
  z-index: 2;
  min-width: 0;
}

.hero-eyebrow {
  display: inline-flex;
  gap: 8px;
  align-items: center;
  padding: 5px 12px;
  color: var(--ink-500);
  font-size: 12px;
  font-weight: 500;
  background: #ffffff;
  border: 1px solid var(--line);
  border-radius: 999px;
}

.pulse-dot {
  width: 8px;
  height: 8px;
  background: #cbd5e1;
  border-radius: 50%;
}

.pulse-dot.up {
  background: #10b981;
  box-shadow: 0 0 0 4px rgba(16, 185, 129, 0.16);
}

.pulse-dot.offline {
  background: #f59e0b;
  box-shadow: 0 0 0 4px rgba(245, 158, 11, 0.16);
}

.hero h2 {
  margin: 16px 0 10px;
  color: var(--ink-900);
  font-size: 30px;
  font-weight: 800;
  letter-spacing: -0.3px;
}

.hero p {
  max-width: 520px;
  margin: 0;
  color: var(--ink-500);
  font-size: 14.5px;
  line-height: 1.8;
}

.hero-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 22px;
}

.hero-actions .el-button {
  height: 42px;
  padding: 0 20px;
  font-weight: 600;
  border-radius: 12px;
}

.hero-actions .el-button--primary {
  box-shadow: 0 10px 20px rgba(79, 70, 229, 0.24);
}

/* Hero 右侧装饰卡片 */
.hero-visual {
  position: relative;
  height: 190px;
}

.visual-orb {
  position: absolute;
  border-radius: 50%;
  filter: blur(2px);
}

.orb-one {
  top: -20px;
  right: 10px;
  width: 150px;
  height: 150px;
  background: radial-gradient(circle at 30% 30%, #c7d2fe, #818cf8 55%, #6366f1);
  opacity: 0.5;
}

.orb-two {
  right: 150px;
  bottom: -30px;
  width: 110px;
  height: 110px;
  background: radial-gradient(circle at 35% 30%, #fde68a, #fbbf24 60%, #f59e0b);
  opacity: 0.42;
}

.visual-card {
  position: absolute;
  z-index: 2;
  padding: 16px 18px;
  background: rgba(255, 255, 255, 0.92);
  border: 1px solid rgba(226, 232, 240, 0.8);
  border-radius: 18px;
  box-shadow: 0 18px 36px rgba(15, 23, 42, 0.1);
  backdrop-filter: blur(10px);
}

.visual-a {
  top: 8px;
  right: 26px;
  width: 190px;
  transform: rotate(-2deg);
}

.visual-label {
  display: block;
  color: var(--ink-400);
  font-size: 12px;
}

.visual-a strong {
  display: block;
  margin: 4px 0 6px;
  color: var(--ink-900);
  font-size: 34px;
  font-weight: 800;
  line-height: 1.1;
}

.visual-a strong small {
  margin-left: 3px;
  color: var(--ink-400);
  font-size: 15px;
  font-weight: 600;
}

.visual-trend {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  color: var(--success-600);
  font-size: 12px;
  font-weight: 600;
}

.visual-trend svg {
  width: 14px;
  height: 14px;
}

.visual-b {
  bottom: 4px;
  left: 6px;
  display: flex;
  gap: 12px;
  align-items: center;
  width: 190px;
  transform: rotate(2deg);
}

.visual-icon {
  display: grid;
  flex-shrink: 0;
  place-items: center;
  width: 40px;
  height: 40px;
  color: #ffffff;
  background: linear-gradient(135deg, #10b981, #34d399);
  border-radius: 12px;
}

.visual-icon svg {
  width: 20px;
  height: 20px;
}

.visual-b strong {
  display: block;
  color: var(--ink-900);
  font-size: 20px;
  font-weight: 800;
  line-height: 1.1;
}

.visual-b small {
  color: var(--ink-400);
  font-size: 11.5px;
}

/* ============ 统计卡片 ============ */
.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.stat-card {
  position: relative;
  padding: 20px 20px 18px;
  overflow: hidden;
  background: #ffffff;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.stat-card:hover {
  box-shadow: 0 16px 36px rgba(15, 23, 42, 0.08);
  transform: translateY(-2px);
}

.stat-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.stat-label {
  color: var(--ink-500);
  font-size: 13px;
  font-weight: 500;
}

.stat-icon {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 13px;
}

.tone-indigo .stat-icon {
  color: #4f46e5;
  background: #eef2ff;
}

.tone-emerald .stat-icon {
  color: #059669;
  background: #ecfdf5;
}

.tone-amber .stat-icon {
  color: #d97706;
  background: #fffbeb;
}

.tone-rose .stat-icon {
  color: #e11d48;
  background: #fff1f2;
}

.stat-value {
  margin: 10px 0 10px;
  color: var(--ink-900);
  font-size: 32px;
  font-weight: 800;
  line-height: 1.15;
  letter-spacing: -0.5px;
}

.stat-value small {
  margin-left: 5px;
  color: var(--ink-400);
  font-size: 13px;
  font-weight: 500;
  letter-spacing: 0;
}

.stat-foot {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.stat-trend {
  font-size: 12px;
  font-weight: 600;
}

.stat-trend.up {
  color: var(--success-600);
}

.stat-trend.down {
  color: var(--success-600);
}

.stat-trend.neutral {
  color: #d97706;
}

.stat-hint {
  color: var(--ink-400);
  font-size: 11.5px;
}

/* ============ 通用面板 ============ */
.panel {
  min-width: 0;
  padding: 22px 22px 20px;
  background: #ffffff;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.table-scroll {
  width: 100%;
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
}

.panel-head {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 14px;
}

.panel-head h3 {
  margin: 0;
  color: var(--ink-900);
  font-size: 16px;
  font-weight: 700;
}

.panel-head p {
  margin: 4px 0 0;
  color: var(--ink-400);
  font-size: 12px;
}

.panel-badge {
  flex-shrink: 0;
  padding: 3px 10px;
  color: var(--brand-600);
  font-size: 11px;
  font-weight: 600;
  background: var(--brand-50);
  border-radius: 999px;
}

/* ============ 图表区 ============ */
.charts-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) minmax(300px, 1fr);
  gap: 20px;
}

/* ============ 底部区 ============ */
.bottom-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.75fr) minmax(300px, 1fr);
  gap: 20px;
  align-items: start;
}

.student-cell {
  display: flex;
  gap: 10px;
  align-items: center;
}

.student-avatar {
  display: grid;
  flex-shrink: 0;
  place-items: center;
  width: 34px;
  height: 34px;
  color: var(--brand-600);
  font-size: 13px;
  font-weight: 700;
  background: var(--brand-50);
  border-radius: 11px;
}

.student-cell strong {
  display: block;
  color: var(--ink-900);
  font-size: 13.5px;
  font-weight: 600;
  line-height: 1.3;
}

.student-cell small {
  color: var(--ink-400);
  font-size: 11.5px;
}

.student-table {
  min-width: 560px;
  --el-table-border-color: #eef2f7;
  --el-table-header-bg-color: #f8f9fc;
  --el-table-header-text-color: #64748b;
  --el-table-row-hover-bg-color: #fafbff;
  --el-table-bg-color: transparent;
  --el-table-tr-bg-color: transparent;
}

.student-table :deep(th.el-table__cell) {
  font-size: 12px;
  font-weight: 600;
}

.student-table :deep(td.el-table__cell) {
  color: var(--ink-700);
  font-size: 13px;
}

.progress-cell {
  display: flex;
  gap: 10px;
  align-items: center;
}

.progress-cell .el-progress {
  flex: 1;
}

.progress-cell span {
  flex-shrink: 0;
  width: 36px;
  color: var(--ink-500);
  font-size: 12px;
  font-weight: 600;
  text-align: right;
}

.activity-list {
  display: flex;
  flex-direction: column;
  gap: 0;
  padding: 0;
  margin: 0;
  list-style: none;
}

.activity-list li {
  position: relative;
  display: flex;
  gap: 12px;
  padding: 0 0 18px;
}

.activity-list li:last-child {
  padding-bottom: 0;
}

.activity-list li:not(:last-child)::before {
  position: absolute;
  top: 16px;
  bottom: 2px;
  left: 5px;
  width: 1px;
  content: '';
  background: #e8ecf5;
}

.activity-dot {
  position: relative;
  z-index: 1;
  flex-shrink: 0;
  width: 11px;
  height: 11px;
  margin-top: 4px;
  border: 2px solid #ffffff;
  border-radius: 50%;
  box-shadow: 0 0 0 2px currentColor;
}

.activity-dot.tone-indigo {
  color: #6366f1;
  background: #6366f1;
}

.activity-dot.tone-emerald {
  color: #10b981;
  background: #10b981;
}

.activity-dot.tone-amber {
  color: #f59e0b;
  background: #f59e0b;
}

.activity-dot.tone-rose {
  color: #f43f5e;
  background: #f43f5e;
}

.activity-body {
  min-width: 0;
}

.activity-meta {
  margin-bottom: 2px;
}

.activity-time {
  color: var(--ink-400);
  font-size: 11.5px;
  font-weight: 600;
}

.activity-body strong {
  display: block;
  color: var(--ink-900);
  font-size: 13px;
  font-weight: 600;
  line-height: 1.55;
}

.activity-body p {
  margin: 3px 0 0;
  color: var(--ink-400);
  font-size: 12px;
  line-height: 1.6;
}

/* ============ 响应式 ============ */
@media (max-width: 1240px) {
  .stats-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .charts-grid,
  .bottom-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 960px) {
  .hero {
    grid-template-columns: 1fr;
    padding: 26px 24px;
  }

  .hero-visual {
    display: none;
  }
}

@media (max-width: 640px) {
  .hero {
    padding: 22px 18px;
    border-radius: 20px;
  }

  .hero h2 {
    font-size: 23px;
  }

  .hero-actions .el-button {
    flex: 1 1 auto;
    margin-left: 0;
  }

  .stats-grid {
    grid-template-columns: 1fr;
  }

  .panel {
    padding: 18px 16px 16px;
  }
}
</style>
