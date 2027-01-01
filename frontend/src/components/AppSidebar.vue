<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { menuItemsForRole } from '@/layouts/menu'
import { useUserStore } from '@/stores/user'

const props = withDefaults(defineProps<{ collapsed?: boolean }>(), { collapsed: false })
const emit = defineEmits<{ navigate: [] }>()
const route = useRoute()
const userStore = useUserStore()
const visibleMenuItems = computed(() => menuItemsForRole(userStore.profile?.roleCode))
</script>

<template>
  <div class="sidebar" :class="{ 'is-collapsed': props.collapsed }">
    <router-link to="/dashboard" class="brand" aria-label="AI 私教首页" @click="emit('navigate')">
      <span class="brand-mark" aria-hidden="true">
        <svg viewBox="0 0 64 64">
          <path d="M32 16 9 27l23 11 19-9.1V40h5V27L32 16Z" fill="#ffffff" />
          <path
            d="M19 35.6V44c0 3.9 5.8 7 13 7s13-3.1 13-7v-8.4L32 41.5 19 35.6Z"
            fill="#ffffff"
            fill-opacity=".9"
          />
          <circle cx="49" cy="16" r="5" fill="#fbbf24" />
        </svg>
      </span>
      <span v-if="!props.collapsed" class="brand-text">
        <strong>AI 私教</strong>
        <small>智慧教学管理平台</small>
      </span>
    </router-link>

    <div v-if="!props.collapsed" class="menu-caption">{{ userStore.profile?.roleCode === 'STUDENT' ? '学生空间' : '教学工作台' }}</div>

    <el-menu
      class="sidebar-menu"
      :default-active="route.path"
      :collapse="props.collapsed"
      :collapse-transition="false"
      router
      @select="emit('navigate')"
    >
      <el-menu-item v-for="item in visibleMenuItems" :key="item.path" :index="item.path">
        <el-icon><component :is="item.icon" /></el-icon>
        <template #title>
          <span class="menu-title">{{ item.title }}</span>
        </template>
      </el-menu-item>
    </el-menu>

    <div v-if="!props.collapsed" class="sidebar-footer">
      <div class="stage-card">
        <span class="stage-dot" aria-hidden="true"></span>
        <div class="stage-text">
          <strong>第二阶段 · 核心教学业务</strong>
          <p>题库 · 作业已接入</p>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.sidebar {
  display: flex;
  flex-direction: column;
  height: 100%;
  padding: 18px 14px 16px;
  overflow: hidden;
  background: #ffffff;
}

.brand {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 2px 6px 16px;
  border-radius: 14px;
}

.brand-mark {
  flex-shrink: 0;
  width: 40px;
  height: 40px;
  overflow: hidden;
  /* 使用 CSS 渐变而非 SVG 内联 gradient，避免桌面侧栏与抽屉同时挂载时 id 冲突 */
  background: linear-gradient(135deg, #4f46e5, #8b5cf6);
  border-radius: 12px;
  box-shadow: 0 8px 18px rgba(79, 70, 229, 0.26);
}

.brand-mark svg {
  width: 100%;
  height: 100%;
}

.brand-text {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
  white-space: nowrap;
}

.brand-text strong {
  color: var(--ink-900);
  font-size: 17px;
  font-weight: 700;
  letter-spacing: 0.4px;
}

.brand-text small {
  margin-top: 4px;
  color: var(--ink-400);
  font-size: 11px;
  letter-spacing: 0.2px;
}

.is-collapsed .brand {
  justify-content: center;
  padding-right: 0;
  padding-left: 0;
}

.menu-caption {
  padding: 8px 12px;
  color: var(--ink-400);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 1.2px;
}

.sidebar-menu {
  flex: 1;
  min-height: 0;
  padding-top: 2px;
  overflow-x: hidden;
  overflow-y: auto;
  background: transparent;
  border-right: none;
}

.sidebar-menu:not(.el-menu--collapse) {
  width: 100%;
}

.sidebar-menu :deep(.el-menu-item) {
  position: relative;
  height: 46px;
  margin: 3px 0;
  padding-left: 14px !important;
  color: var(--ink-500);
  font-size: 14px;
  font-weight: 500;
  line-height: 46px;
  border-radius: 12px;
}

.sidebar-menu :deep(.el-menu-item .el-icon) {
  margin-right: 10px;
  color: inherit;
  font-size: 18px;
}

.sidebar-menu :deep(.el-menu-item:hover) {
  color: var(--ink-900);
  background: #f4f6fb;
}

.sidebar-menu :deep(.el-menu-item.is-active) {
  color: var(--brand-600);
  font-weight: 600;
  background: linear-gradient(90deg, #eef2ff 0%, #f5f3ff 100%);
}

.sidebar-menu :deep(.el-menu-item.is-active::before) {
  position: absolute;
  top: 12px;
  bottom: 12px;
  left: 0;
  width: 3px;
  content: '';
  background: var(--brand-600);
  border-radius: 0 3px 3px 0;
}

.sidebar-menu.el-menu--collapse {
  width: 100%;
}

.sidebar-menu.el-menu--collapse :deep(.el-menu-item) {
  justify-content: center;
  padding: 0 !important;
}

.sidebar-menu.el-menu--collapse :deep(.el-menu-item .el-icon) {
  margin-right: 0;
}

.menu-title {
  white-space: nowrap;
}

.sidebar-footer {
  padding-top: 14px;
}

.stage-card {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  padding: 12px 13px;
  background: linear-gradient(135deg, #f5f6ff, #f8f5ff);
  border: 1px solid #e8e9fb;
  border-radius: 14px;
}

.stage-dot {
  flex-shrink: 0;
  width: 8px;
  height: 8px;
  margin-top: 5px;
  background: #10b981;
  border-radius: 50%;
  box-shadow: 0 0 0 4px rgba(16, 185, 129, 0.14);
}

.stage-text strong {
  display: block;
  color: var(--ink-700);
  font-size: 12px;
  font-weight: 600;
}

.stage-text p {
  margin: 3px 0 0;
  color: var(--ink-400);
  font-size: 11px;
  line-height: 1.5;
}
</style>
