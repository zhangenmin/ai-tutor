<script setup lang="ts">
import type { Component } from 'vue'
import { CircleCheck, Flag } from '@element-plus/icons-vue'

defineProps<{
  eyebrow: string
  title: string
  description: string
  icon: Component
  stage: string
  features: string[]
  backendModule: string
  nextStep: string
}>()
</script>

<template>
  <div class="placeholder-page">
    <section class="placeholder-hero">
      <div class="hero-icon">
        <el-icon :size="30"><component :is="icon" /></el-icon>
      </div>
      <div class="hero-copy">
        <span class="eyebrow">{{ eyebrow }}</span>
        <h2>{{ title }}</h2>
        <p>{{ description }}</p>
      </div>
      <span class="stage-tag">{{ stage }}</span>
    </section>

    <div class="placeholder-grid">
      <section class="panel">
        <header class="panel-head">
          <h3>计划能力</h3>
          <p>以下能力将在后续阶段基于当前基础架构逐步交付</p>
        </header>
        <ul class="feature-list">
          <li v-for="feature in features" :key="feature">
            <span class="feature-check">
              <el-icon><CircleCheck /></el-icon>
            </span>
            <span>{{ feature }}</span>
          </li>
        </ul>
      </section>

      <aside class="panel">
        <header class="panel-head">
          <h3>技术就绪度</h3>
          <p>当前基础架构已为该模块预留的位置</p>
        </header>
        <dl class="readiness-list">
          <div>
            <dt>所属后端模块</dt>
            <dd><code>{{ backendModule }}</code></dd>
          </div>
          <div>
            <dt>当前阶段</dt>
            <dd>{{ stage }}</dd>
          </div>
          <div>
            <dt>多租户隔离</dt>
            <dd>已具备（tenant_id + 租户拦截器）</dd>
          </div>
          <div>
            <dt>统一响应与异常</dt>
            <dd>已具备（ApiResponse + 全局异常处理）</dd>
          </div>
        </dl>
        <div class="next-step">
          <el-icon><Flag /></el-icon>
          <p>{{ nextStep }}</p>
        </div>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.placeholder-page {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.placeholder-hero {
  position: relative;
  display: flex;
  gap: 20px;
  align-items: flex-start;
  padding: 28px;
  overflow: hidden;
  background: #ffffff;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.placeholder-hero::after {
  position: absolute;
  top: -100px;
  right: -80px;
  width: 280px;
  height: 280px;
  pointer-events: none;
  content: '';
  background: radial-gradient(circle, rgba(99, 102, 241, 0.14), rgba(99, 102, 241, 0) 68%);
  border-radius: 50%;
}

.hero-icon {
  display: grid;
  flex-shrink: 0;
  place-items: center;
  width: 64px;
  height: 64px;
  color: #ffffff;
  background: linear-gradient(135deg, #4f46e5, #8b5cf6);
  border-radius: 18px;
  box-shadow: 0 12px 24px rgba(79, 70, 229, 0.25);
}

.hero-copy {
  position: relative;
  z-index: 1;
  min-width: 0;
}

.eyebrow {
  color: var(--brand-500);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 1.4px;
}

.hero-copy h2 {
  margin: 6px 0 8px;
  color: var(--ink-900);
  font-size: 24px;
  font-weight: 700;
}

.hero-copy p {
  max-width: 640px;
  margin: 0;
  color: var(--ink-500);
  font-size: 14px;
  line-height: 1.75;
}

.stage-tag {
  position: relative;
  z-index: 1;
  flex-shrink: 0;
  padding: 6px 13px;
  margin-left: auto;
  color: var(--brand-600);
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
  background: var(--brand-50);
  border-radius: 999px;
}

.placeholder-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.5fr) minmax(290px, 1fr);
  gap: 20px;
  align-items: start;
}

.panel {
  padding: 24px;
  background: #ffffff;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.panel-head {
  margin-bottom: 16px;
}

.panel-head h3 {
  margin: 0;
  color: var(--ink-900);
  font-size: 16px;
  font-weight: 700;
}

.panel-head p {
  margin: 5px 0 0;
  color: var(--ink-400);
  font-size: 12px;
  line-height: 1.6;
}

.feature-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  padding: 0;
  margin: 0;
  list-style: none;
}

.feature-list li {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  padding: 15px 16px;
  color: var(--ink-700);
  font-size: 14px;
  font-weight: 500;
  line-height: 1.6;
  background: #fafbff;
  border: 1px solid #eef1fa;
  border-radius: var(--radius-md);
}

.feature-check {
  display: inline-flex;
  flex-shrink: 0;
  margin-top: 2px;
  color: var(--brand-500);
  font-size: 17px;
}

.readiness-list {
  display: flex;
  flex-direction: column;
  gap: 0;
  padding: 0;
  margin: 0;
}

.readiness-list div {
  display: flex;
  gap: 12px;
  align-items: baseline;
  justify-content: space-between;
  padding: 12px 0;
  border-bottom: 1px dashed #e8ecf5;
}

.readiness-list div:last-child {
  border-bottom: none;
}

.readiness-list dt {
  flex-shrink: 0;
  color: var(--ink-400);
  font-size: 12.5px;
}

.readiness-list dd {
  margin: 0;
  color: var(--ink-700);
  font-size: 12.5px;
  font-weight: 500;
  text-align: right;
}

.readiness-list code {
  padding: 3px 8px;
  color: var(--brand-600);
  font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', monospace;
  font-size: 12px;
  background: var(--brand-50);
  border-radius: 7px;
}

.next-step {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  padding: 13px 14px;
  margin-top: 14px;
  color: #92400e;
  font-size: 12.5px;
  line-height: 1.7;
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: var(--radius-md);
}

.next-step .el-icon {
  flex-shrink: 0;
  margin-top: 3px;
  font-size: 15px;
}

.next-step p {
  margin: 0;
}

@media (max-width: 1000px) {
  .placeholder-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .placeholder-hero {
    flex-wrap: wrap;
    padding: 20px;
  }

  .hero-icon {
    width: 52px;
    height: 52px;
    border-radius: 15px;
  }

  .hero-copy {
    flex: 1 1 200px;
  }

  .hero-copy h2 {
    font-size: 21px;
  }

  .stage-tag {
    margin-left: 0;
  }

  .panel {
    padding: 18px;
  }

  .feature-list {
    grid-template-columns: 1fr;
  }

  .readiness-list div {
    flex-direction: column;
    gap: 4px;
    align-items: flex-start;
  }

  .readiness-list dd {
    text-align: left;
  }
}
</style>
