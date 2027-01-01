<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { ArrowRight, Lock, OfficeBuilding, User } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { getErrorMessage } from '@/utils/error'
import { resolveSafeRedirect } from '@/utils/redirect'
import type { LoginRequest } from '@/types/api'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const formRef = ref<FormInstance>()
const loading = ref(false)
const errorMessage = ref('')

const form = reactive<LoginRequest>({
  tenantCode: 'demo',
  username: '',
  password: '',
})

const rules: FormRules<LoginRequest> = {
  tenantCode: [
    { required: true, whitespace: true, message: '请输入租户编码', trigger: 'blur' },
    { max: 64, message: '租户编码长度不能超过 64 个字符', trigger: 'blur' },
  ],
  username: [
    { required: true, whitespace: true, message: '请输入用户名', trigger: 'blur' },
    { max: 64, message: '用户名长度不能超过 64 个字符', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { max: 100, message: '密码长度不能超过 100 个字符', trigger: 'blur' },
  ],
}

async function handleLogin() {
  if (!formRef.value || loading.value) {
    return
  }
  errorMessage.value = ''
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  loading.value = true
  try {
    await userStore.login({
      tenantCode: form.tenantCode.trim(),
      username: form.username.trim(),
      // 密码原样提交，不做 trim；不会写入 localStorage 或日志
      password: form.password,
    })
    ElMessage.success('登录成功')
    const fallback = userStore.profile?.roleCode === 'STUDENT' ? '/my-homeworks' : undefined
    await router.replace(route.query.redirect ? resolveSafeRedirect(route.query.redirect) : resolveSafeRedirect(fallback))
  } catch (error) {
    errorMessage.value = getErrorMessage(error, '登录失败，请稍后重试')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-shell">
      <section class="login-showcase">
        <div class="brand">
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
          <span class="brand-text">
            <strong>AI 私教</strong>
            <small>智慧教学管理平台</small>
          </span>
        </div>

        <div class="showcase-body">
          <span class="eyebrow">AI TUTOR · 教学工作台</span>
          <h1>让每一位老师，<br />都拥有得力的 AI 助教</h1>
          <p>
            登录后管理学生档案与教学数据，为智能出题、作业批改与学习报告打好真实数据基础。
          </p>
          <ul class="feature-list">
            <li>学生档案真实接入，租户数据自动隔离</li>
            <li>无状态 JWT 登录认证，接口统一鉴权</li>
            <li>统一错误提示与完整加载状态反馈</li>
          </ul>
        </div>

        <p class="showcase-foot">AI 私教 v1.0.0 · 第二阶段 · 认证与学生档案</p>
        <span class="orb orb-one" aria-hidden="true"></span>
        <span class="orb orb-two" aria-hidden="true"></span>
      </section>

      <section class="login-panel">
        <header class="panel-head">
          <span class="eyebrow">SIGN IN</span>
          <h2>欢迎回来</h2>
          <p>请使用租户编码、用户名和密码登录教学工作台</p>
        </header>

        <el-alert
          v-if="errorMessage"
          :title="errorMessage"
          type="error"
          show-icon
          :closable="false"
          class="login-alert"
        />

        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          size="large"
          @submit.prevent="handleLogin"
        >
          <el-form-item label="租户编码" prop="tenantCode">
            <el-input
              v-model="form.tenantCode"
              placeholder="例如 demo"
              :prefix-icon="OfficeBuilding"
              autocomplete="organization"
              maxlength="64"
            />
          </el-form-item>

          <el-form-item label="用户名" prop="username">
            <el-input
              v-model="form.username"
              placeholder="请输入用户名"
              :prefix-icon="User"
              autocomplete="username"
              maxlength="64"
            />
          </el-form-item>

          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              type="password"
              placeholder="请输入密码"
              :prefix-icon="Lock"
              autocomplete="current-password"
              maxlength="100"
              show-password
            />
          </el-form-item>

          <el-button
            type="primary"
            native-type="submit"
            size="large"
            class="login-submit"
            :loading="loading"
          >
            {{ loading ? '正在登录…' : '登录' }}
            <el-icon v-if="!loading" class="el-icon--right"><ArrowRight /></el-icon>
          </el-button>
        </el-form>

        <p class="login-note">
          登录状态仅保存在当前浏览器（JWT），不会在本地保存密码。本地演示账号见 README。
        </p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  position: relative;
  display: grid;
  place-items: center;
  min-height: 100vh;
  padding: 28px;
  overflow: hidden;
  background:
    radial-gradient(circle at 12% 12%, rgba(99, 102, 241, 0.14), transparent 42%),
    radial-gradient(circle at 88% 82%, rgba(245, 158, 11, 0.12), transparent 38%),
    var(--canvas);
}

.login-shell {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 0.95fr);
  width: min(1060px, 100%);
  overflow: hidden;
  background: #ffffff;
  border: 1px solid var(--line);
  border-radius: 28px;
  box-shadow: 0 30px 80px rgba(15, 23, 42, 0.12);
}

.login-showcase {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  min-height: 600px;
  padding: 42px 44px 34px;
  overflow: hidden;
  color: #ffffff;
  background: linear-gradient(150deg, #3730a3 0%, #4f46e5 48%, #7c3aed 100%);
}

.brand {
  position: relative;
  z-index: 1;
  display: flex;
  gap: 12px;
  align-items: center;
}

.brand-mark {
  display: block;
  flex-shrink: 0;
  width: 44px;
  height: 44px;
  overflow: hidden;
  background: rgba(255, 255, 255, 0.16);
  border: 1px solid rgba(255, 255, 255, 0.26);
  border-radius: 13px;
}

.brand-mark svg {
  width: 100%;
  height: 100%;
}

.brand-text {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.brand-text strong {
  font-size: 19px;
  font-weight: 700;
  letter-spacing: 0.4px;
}

.brand-text small {
  margin-top: 4px;
  color: rgba(255, 255, 255, 0.72);
  font-size: 11.5px;
  letter-spacing: 0.3px;
}

.showcase-body {
  position: relative;
  z-index: 1;
  max-width: 430px;
  margin: 36px 0;
}

.eyebrow {
  color: #a5b4fc;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 1.6px;
}

.showcase-body h1 {
  margin: 14px 0 18px;
  font-size: 36px;
  font-weight: 800;
  line-height: 1.32;
  letter-spacing: 0.5px;
}

.showcase-body p {
  margin: 0;
  color: rgba(255, 255, 255, 0.8);
  font-size: 14.5px;
  line-height: 1.8;
}

.feature-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 0;
  margin: 28px 0 0;
  list-style: none;
}

.feature-list li {
  position: relative;
  padding-left: 24px;
  color: rgba(255, 255, 255, 0.92);
  font-size: 13.5px;
  line-height: 1.6;
}

.feature-list li::before {
  position: absolute;
  top: 7px;
  left: 0;
  width: 8px;
  height: 8px;
  content: '';
  background: #fbbf24;
  border-radius: 50%;
  box-shadow: 0 0 0 4px rgba(251, 191, 36, 0.18);
}

.showcase-foot {
  position: relative;
  z-index: 1;
  margin: 0;
  color: rgba(255, 255, 255, 0.6);
  font-size: 12px;
  letter-spacing: 0.2px;
}

.orb {
  position: absolute;
  pointer-events: none;
  border-radius: 50%;
}

.orb-one {
  top: -90px;
  right: -80px;
  width: 280px;
  height: 280px;
  background: radial-gradient(circle at 35% 30%, rgba(255, 255, 255, 0.24), transparent 68%);
}

.orb-two {
  bottom: -110px;
  left: -70px;
  width: 300px;
  height: 300px;
  background: radial-gradient(circle at 60% 40%, rgba(251, 191, 36, 0.22), transparent 66%);
}

.login-panel {
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 48px 52px 42px;
}

.panel-head {
  margin-bottom: 24px;
}

.panel-head .eyebrow {
  color: var(--brand-500);
}

.panel-head h2 {
  margin: 8px 0 8px;
  color: var(--ink-900);
  font-size: 28px;
  font-weight: 800;
  letter-spacing: 0.3px;
}

.panel-head p {
  margin: 0;
  color: var(--ink-500);
  font-size: 13.5px;
  line-height: 1.7;
}

.login-alert {
  margin-bottom: 18px;
  border-radius: 12px;
}

.login-panel :deep(.el-form-item) {
  margin-bottom: 20px;
}

.login-panel :deep(.el-form-item__label) {
  padding-bottom: 7px;
  color: var(--ink-700);
  font-size: 13px;
  font-weight: 600;
  line-height: 1.2;
}

.login-panel :deep(.el-input__wrapper) {
  min-height: 46px;
  border-radius: 12px;
}

.login-submit {
  width: 100%;
  height: 46px;
  margin-top: 6px;
  font-size: 15px;
  font-weight: 600;
  border-radius: 12px;
  box-shadow: 0 12px 24px rgba(79, 70, 229, 0.24);
}

.login-note {
  margin: 20px 0 0;
  color: var(--ink-400);
  font-size: 12px;
  line-height: 1.7;
  text-align: center;
}

@media (max-width: 860px) {
  .login-page {
    display: block;
    padding: 18px 14px;
    overflow: visible;
  }

  .login-shell {
    grid-template-columns: 1fr;
    max-width: 480px;
    margin: 0 auto;
    border-radius: 22px;
  }

  .login-showcase {
    min-height: 0;
    padding: 22px 22px 20px;
  }

  .brand-mark {
    width: 38px;
    height: 38px;
    border-radius: 11px;
  }

  .showcase-body {
    margin: 20px 0 0;
  }

  .showcase-body .eyebrow,
  .showcase-body p,
  .feature-list,
  .showcase-foot {
    display: none;
  }

  .showcase-body h1 {
    margin: 0;
    font-size: 21px;
    line-height: 1.45;
  }

  .login-panel {
    padding: 26px 22px 22px;
  }

  .panel-head {
    margin-bottom: 18px;
  }

  .panel-head h2 {
    font-size: 23px;
  }

  .login-panel :deep(.el-form-item) {
    margin-bottom: 16px;
  }
}
</style>
