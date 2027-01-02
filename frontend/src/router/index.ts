import { createRouter, createWebHistory, type RouteLocationRaw, type RouteRecordRaw } from 'vue-router'
import AppLayout from '@/layouts/AppLayout.vue'
import { useUserStore } from '@/stores/user'
import { resolveSafeRedirect } from '@/utils/redirect'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    /** 公开页面（如登录页）：无需登录即可访问 */
    public?: boolean
    /** 需要登录才能访问 */
    requiresAuth?: boolean
  }
}

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/login/LoginView.vue'),
    meta: { title: '登录', public: true },
  },
  {
    path: '/',
    component: AppLayout,
    redirect: '/dashboard',
    meta: { requiresAuth: true },
    children: [
      {
        path: 'dashboard',
        name: 'dashboard',
        component: () => import('@/views/dashboard/DashboardView.vue'),
        meta: { title: '首页' },
      },
      {
        path: 'students',
        name: 'students',
        component: () => import('@/views/students/StudentListView.vue'),
        meta: { title: '学生档案' },
      },
      {
        path: 'subjects',
        name: 'subjects',
        component: () => import('@/views/subjects/SubjectListView.vue'),
        meta: { title: '科目管理' },
      },
      {
        path: 'knowledge-points',
        name: 'knowledge-points',
        component: () => import('@/views/knowledge/KnowledgePointListView.vue'),
        meta: { title: '知识点管理' },
      },
      {
        path: 'ai-question',
        name: 'ai-question',
        component: () => import('@/views/ai-question/AiQuestionView.vue'),
        meta: { title: '题库管理' },
      },
      {
        path: 'homework-review',
        name: 'homework-review',
        component: () => import('@/views/homework/HomeworkReviewView.vue'),
        meta: { title: '作业管理' },
      },
      {
        path: 'my-homeworks',
        name: 'my-homeworks',
        component: () => import('@/views/homework/StudentHomeworkView.vue'),
        meta: { title: '我的作业' },
      },
      {
        path: 'wrong-book',
        name: 'wrong-book',
        component: () => import('@/views/wrong-book/WrongBookView.vue'),
        meta: { title: '错题本' },
      },
      {
        path: 'learning-report',
        name: 'learning-report',
        component: () => import('@/views/report/LearningReportView.vue'),
        meta: { title: '学习报告' },
      },
      {
        path: 'settings',
        name: 'settings',
        component: () => import('@/views/settings/SettingsView.vue'),
        meta: { title: '系统设置' },
      },
    ],
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/dashboard',
  },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
  scrollBehavior: () => ({ top: 0 }),
})

function loginLocation(redirectPath?: string): RouteLocationRaw {
  const query = redirectPath && redirectPath !== '/' ? { redirect: redirectPath } : {}
  return { name: 'login', query }
}

router.beforeEach(async (to) => {
  const userStore = useUserStore()

  // 公开页面：已登录用户访问登录页时自动跳转首页（或登录前想访问的目标页）
  if (to.meta.public) {
    if (!userStore.isLoggedIn) {
      return true
    }
    if (await userStore.ensureSession()) {
      if (userStore.profile?.roleCode === 'STUDENT' && !to.query.redirect) {
        return { name: 'my-homeworks' }
      }
      return resolveSafeRedirect(to.query.redirect)
    }
    return true
  }

  const requiresAuth = to.matched.some((record) => record.meta.requiresAuth)
  if (!requiresAuth) {
    return true
  }

  // 未登录：记录目标地址并跳转登录页
  if (!userStore.isLoggedIn) {
    return loginLocation(to.fullPath)
  }

  // 已有令牌但尚未校验（如刷新页面）：通过 GET /api/auth/me 校验并加载当前用户
  const valid = await userStore.ensureSession()
  if (!valid) {
    return loginLocation(to.fullPath)
  }
  const role = userStore.profile?.roleCode
  const isTeacher = role === 'TEACHER' || role === 'TENANT_ADMIN'
  if (role === 'STUDENT' && (to.path === '/dashboard' || to.name === 'students')) {
    return { name: 'my-homeworks' }
  }
  if ((to.name === 'students' && !isTeacher) || (to.name === 'wrong-book' && !isTeacher && role !== 'STUDENT')) {
    return { name: 'dashboard' }
  }
  return true
})

router.afterEach((to) => {
  const title = typeof to.meta.title === 'string' ? to.meta.title : ''
  document.title = title ? `${title} · AI 私教` : 'AI 私教 · 智慧教学管理平台'
})

export default router
