import { defineStore } from 'pinia'
import { ref } from 'vue'

const COLLAPSE_STORAGE_KEY = 'ai-tutor-sidebar-collapsed'

/**
 * 全局界面状态：桌面端侧边栏折叠、移动端抽屉菜单。
 */
export const useAppStore = defineStore('app', () => {
  const sidebarCollapsed = ref(localStorage.getItem(COLLAPSE_STORAGE_KEY) === '1')
  const mobileMenuOpen = ref(false)

  function toggleSidebar() {
    sidebarCollapsed.value = !sidebarCollapsed.value
    localStorage.setItem(COLLAPSE_STORAGE_KEY, sidebarCollapsed.value ? '1' : '0')
  }

  function toggleMobileMenu() {
    mobileMenuOpen.value = !mobileMenuOpen.value
  }

  function closeMobileMenu() {
    mobileMenuOpen.value = false
  }

  return {
    sidebarCollapsed,
    mobileMenuOpen,
    toggleSidebar,
    toggleMobileMenu,
    closeMobileMenu,
  }
})
