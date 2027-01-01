<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowDown, Expand, Fold } from '@element-plus/icons-vue'
import AppSidebar from '@/components/AppSidebar.vue'
import { menuItemsForRole } from './menu'
import { useAppStore } from '@/stores/app'
import { useUserStore } from '@/stores/user'

const MOBILE_BREAKPOINT = 900

const route = useRoute()
const router = useRouter()
const appStore = useAppStore()
const userStore = useUserStore()

const isMobile = ref(window.innerWidth < MOBILE_BREAKPOINT)

const visibleMenuItems = computed(() => menuItemsForRole(userStore.profile?.roleCode))
const currentMenu = computed(() => visibleMenuItems.value.find((item) => item.path === route.path))
const currentTitle = computed(
  () => currentMenu.value?.title ?? (typeof route.meta.title === 'string' ? route.meta.title : ''),
)
const currentDescription = computed(() => currentMenu.value?.description ?? '')
const todayLabel = computed(() =>
  new Intl.DateTimeFormat('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' }).format(new Date()),
)

function handleResize() {
  const mobile = window.innerWidth < MOBILE_BREAKPOINT
  if (isMobile.value && !mobile) {
    appStore.closeMobileMenu()
  }
  isMobile.value = mobile
}

function toggleNavigation() {
  if (isMobile.value) {
    appStore.toggleMobileMenu()
  } else {
    appStore.toggleSidebar()
  }
}

function handleUserCommand(command: string | number | object) {
  if (command === 'settings') {
    void router.push('/settings')
    return
  }
  if (command === 'logout') {
    // JWT 为无状态令牌：清理本地会话即完成退出
    userStore.logout()
    ElMessage.success('已退出登录')
    void router.replace({ name: 'login' })
  }
}

watch(
  () => route.fullPath,
  () => appStore.closeMobileMenu(),
)

onMounted(() => window.addEventListener('resize', handleResize))
onBeforeUnmount(() => window.removeEventListener('resize', handleResize))
</script>

<template>
  <div class="app-shell">
    <aside class="desktop-sidebar" :class="{ 'is-collapsed': appStore.sidebarCollapsed }">
      <AppSidebar :collapsed="appStore.sidebarCollapsed" />
    </aside>

    <el-drawer
      v-model="appStore.mobileMenuOpen"
      direction="ltr"
      :with-header="false"
      size="264px"
      class="mobile-drawer"
      append-to-body
    >
      <AppSidebar @navigate="appStore.closeMobileMenu" />
    </el-drawer>

    <div class="app-main">
      <header class="app-header">
        <div class="header-left">
          <button
            class="icon-button"
            type="button"
            :aria-label="isMobile ? '打开导航菜单' : appStore.sidebarCollapsed ? '展开侧边栏' : '收起侧边栏'"
            @click="toggleNavigation"
          >
            <el-icon :size="20">
              <Expand v-if="isMobile || appStore.sidebarCollapsed" />
              <Fold v-else />
            </el-icon>
          </button>
          <div class="header-title">
            <h1>{{ currentTitle }}</h1>
            <p>{{ currentDescription }}</p>
          </div>
        </div>

        <div class="header-right">
          <span class="date-chip">{{ todayLabel }}</span>
          <el-dropdown trigger="click" placement="bottom-end" @command="handleUserCommand">
            <button class="user-chip" type="button" aria-label="打开用户菜单">
              <span class="user-avatar" aria-hidden="true">{{ userStore.avatarText }}</span>
              <span class="user-meta">
                <strong>{{ userStore.displayName }}</strong>
                <small>{{ userStore.tenantLabel }} · {{ userStore.roleLabel }}</small>
              </span>
              <el-icon class="user-caret" :size="14" aria-hidden="true"><ArrowDown /></el-icon>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="settings">系统设置</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>

      <main class="app-content">
        <router-view v-slot="{ Component }">
          <transition name="page-fade" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </main>
    </div>
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  background: var(--canvas);
}

.desktop-sidebar {
  position: fixed;
  inset: 0 auto 0 0;
  z-index: 30;
  width: var(--sidebar-width);
  background: #ffffff;
  border-right: 1px solid var(--line);
  transition: width 0.22s ease;
}

.desktop-sidebar.is-collapsed {
  width: var(--sidebar-collapsed-width);
}

.app-main {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  margin-left: var(--sidebar-width);
  transition: margin-left 0.22s ease;
}

.desktop-sidebar.is-collapsed + .app-main {
  margin-left: var(--sidebar-collapsed-width);
}

.app-header {
  position: sticky;
  top: 0;
  z-index: 20;
  display: flex;
  gap: 16px;
  align-items: center;
  justify-content: space-between;
  height: var(--header-height);
  padding: 0 28px;
  background: rgba(245, 247, 251, 0.88);
  border-bottom: 1px solid rgba(226, 232, 240, 0.65);
  backdrop-filter: blur(14px);
}

.header-left {
  display: flex;
  gap: 14px;
  align-items: center;
  min-width: 0;
}

.icon-button {
  display: grid;
  flex-shrink: 0;
  place-items: center;
  width: 40px;
  height: 40px;
  color: var(--ink-500);
  cursor: pointer;
  background: #ffffff;
  border: 1px solid var(--line);
  border-radius: 12px;
  transition: color 0.18s ease, border-color 0.18s ease, box-shadow 0.18s ease;
}

.icon-button:hover {
  color: var(--brand-600);
  border-color: #cfd4f8;
  box-shadow: 0 6px 16px rgba(79, 70, 229, 0.1);
}

.header-title {
  min-width: 0;
}

.header-title h1 {
  margin: 0;
  overflow: hidden;
  color: var(--ink-900);
  font-size: 19px;
  font-weight: 700;
  line-height: 1.3;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.header-title p {
  margin: 3px 0 0;
  overflow: hidden;
  color: var(--ink-400);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.header-right {
  display: flex;
  flex-shrink: 0;
  gap: 14px;
  align-items: center;
}

.date-chip {
  padding: 6px 12px;
  color: var(--ink-500);
  font-size: 12px;
  white-space: nowrap;
  background: #ffffff;
  border: 1px solid var(--line);
  border-radius: 999px;
}

.user-chip {
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 5px 12px 5px 6px;
  color: inherit;
  font: inherit;
  cursor: pointer;
  background: #ffffff;
  border: 1px solid var(--line);
  border-radius: 999px;
  transition: border-color 0.18s ease, box-shadow 0.18s ease;
}

.user-chip:hover {
  border-color: #cfd4f8;
  box-shadow: 0 6px 16px rgba(79, 70, 229, 0.1);
}

.user-caret {
  flex-shrink: 0;
  color: var(--ink-400);
}

.user-avatar {
  display: grid;
  flex-shrink: 0;
  place-items: center;
  width: 34px;
  height: 34px;
  color: #ffffff;
  font-size: 14px;
  font-weight: 600;
  background: linear-gradient(135deg, #6366f1, #8b5cf6);
  border-radius: 50%;
}

.user-meta {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
  white-space: nowrap;
}

.user-meta strong {
  color: var(--ink-900);
  font-size: 13px;
  font-weight: 600;
}

.user-meta small {
  margin-top: 2px;
  color: var(--ink-400);
  font-size: 11px;
}

.app-content {
  flex: 1;
  width: 100%;
  max-width: 1560px;
  padding: 24px 28px 36px;
  margin: 0 auto;
}

@media (max-width: 1180px) {
  .date-chip {
    display: none;
  }
}

@media (max-width: 900px) {
  .desktop-sidebar {
    display: none;
  }

  .app-main {
    margin-left: 0 !important;
  }

  .app-header {
    height: 68px;
    padding: 0 16px;
  }

  .header-left {
    gap: 10px;
  }

  .header-title h1 {
    font-size: 17px;
  }

  .header-title p {
    display: none;
  }

  .user-chip {
    padding: 4px;
    background: transparent;
    border: none;
  }

  .user-meta,
  .user-caret {
    display: none;
  }

  .app-content {
    padding: 16px 16px 28px;
  }
}
</style>
