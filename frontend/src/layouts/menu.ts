import type { Component } from 'vue'
import {
  Collection,
  DataAnalysis,
  EditPen,
  HomeFilled,
  MagicStick,
  Notebook,
  Reading,
  Setting,
  User,
} from '@element-plus/icons-vue'

export interface MenuItem {
  path: string
  title: string
  description: string
  icon: Component
}

/**
 * 左侧菜单唯一数据源：路由路径、页面标题与图标保持一致。
 */
export const menuItems: MenuItem[] = [
  { path: '/dashboard', title: '首页', description: '学习概览与教学动态', icon: HomeFilled },
  { path: '/students', title: '学生档案', description: '学生信息与学情档案', icon: User },
  { path: '/subjects', title: '科目管理', description: '学段、年级与科目配置', icon: Reading },
  { path: '/knowledge-points', title: '知识点管理', description: '知识点树与层级维护', icon: Collection },
  { path: '/ai-question', title: '题库管理', description: '题目、答案与版本维护', icon: MagicStick },
  { path: '/homework-review', title: '作业管理', description: '作业布置 · 提交跟踪 · 人工批改', icon: EditPen },
  { path: '/wrong-book', title: '错题本', description: '失分题归档与复习记录', icon: Notebook },
  { path: '/learning-report', title: '学习报告', description: '学情分析与成长报告', icon: DataAnalysis },
  { path: '/settings', title: '系统设置', description: '租户、账号与模型配置', icon: Setting },
]

const STUDENT_MENU_ITEMS: MenuItem[] = [
  { path: '/my-homeworks', title: '我的作业', description: '查看作业、提交作答与批改反馈', icon: EditPen },
  { path: '/wrong-book', title: '错题本', description: '复习错题与掌握自评', icon: Notebook },
  { path: '/settings', title: '系统设置', description: '当前账号与租户信息', icon: Setting },
]

/**
 * 按登录角色返回可见菜单：学生展示本人作业、错题本和系统设置；教师与管理员展示教学管理菜单。
 */
export function menuItemsForRole(roleCode?: string | null): MenuItem[] {
  if (roleCode === 'STUDENT') {
    return STUDENT_MENU_ITEMS
  }
  if (roleCode === 'TEACHER' || roleCode === 'TENANT_ADMIN') {
    return menuItems
  }
  return menuItems.filter((item) => item.path !== '/students' && item.path !== '/wrong-book')
}
