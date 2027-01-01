<script setup lang="ts">
import { computed } from 'vue'
import { ElMessageBox } from 'element-plus'
import { Key, Lock, OfficeBuilding, User } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const profile = computed(() => userStore.profile)

function handleChangePassword() {
  void ElMessageBox.alert(
    '后端尚未提供修改密码接口，本入口暂未实现，不会提交任何修改，也不会伪造成功结果。接口就绪后将在此处接入。',
    '修改密码（暂未实现）',
    {
      confirmButtonText: '我知道了',
      type: 'info',
    },
  ).catch(() => undefined)
}
</script>

<template>
  <div class="settings-page">
    <!-- 账号概览 -->
    <section class="panel profile-hero">
      <span class="profile-avatar" aria-hidden="true">{{ userStore.avatarText }}</span>
      <div class="profile-copy">
        <span class="eyebrow">ACCOUNT &amp; TENANT</span>
        <h2>{{ userStore.displayName }}</h2>
        <p>{{ profile?.username || '—' }} · {{ profile?.email || '未设置邮箱' }}</p>
      </div>
      <div class="profile-tags">
        <el-tag type="success" effect="light" round>{{ userStore.roleLabel }}</el-tag>
        <el-tag type="primary" effect="plain" round>{{ userStore.tenantLabel }}</el-tag>
      </div>
    </section>

    <div class="settings-grid">
      <!-- 当前登录用户 -->
      <section class="panel">
        <header class="panel-head">
          <span class="panel-icon"><el-icon><User /></el-icon></span>
          <div>
            <h3>当前登录用户</h3>
            <p>来自 GET /api/auth/me 的实时账号信息</p>
          </div>
        </header>
        <dl class="info-list">
          <div>
            <dt>用户 ID</dt>
            <dd>{{ profile?.id ?? '—' }}</dd>
          </div>
          <div>
            <dt>用户名</dt>
            <dd>{{ profile?.username || '—' }}</dd>
          </div>
          <div>
            <dt>昵称</dt>
            <dd>{{ profile?.nickname || '—' }}</dd>
          </div>
          <div>
            <dt>邮箱</dt>
            <dd>{{ profile?.email || '未设置' }}</dd>
          </div>
          <div>
            <dt>角色</dt>
            <dd>
              <span>{{ userStore.roleLabel }}</span>
              <code v-if="profile?.roleCode">{{ profile.roleCode }}</code>
            </dd>
          </div>
        </dl>
      </section>

      <!-- 当前租户 -->
      <section class="panel">
        <header class="panel-head">
          <span class="panel-icon tenant"><el-icon><OfficeBuilding /></el-icon></span>
          <div>
            <h3>当前租户</h3>
            <p>数据访问范围由登录令牌中的租户上下文决定</p>
          </div>
        </header>
        <dl class="info-list">
          <div>
            <dt>租户名称</dt>
            <dd>{{ profile?.tenantName || '—' }}</dd>
          </div>
          <div>
            <dt>租户编码</dt>
            <dd><code>{{ profile?.tenantCode || '—' }}</code></dd>
          </div>
          <div>
            <dt>租户 ID</dt>
            <dd>{{ profile?.tenantId ?? '—' }}</dd>
          </div>
        </dl>
        <p class="tenant-note">
          租户 ID 仅由后端根据认证上下文解析并写入数据访问条件，前端不会也不能通过传入 tenant_id 访问其他租户的数据。
        </p>
      </section>

      <!-- 修改密码入口 -->
      <section class="panel security-panel">
        <header class="panel-head">
          <span class="panel-icon security"><el-icon><Key /></el-icon></span>
          <div>
            <h3>账号安全</h3>
            <p>密码与登录凭证管理</p>
          </div>
        </header>
        <div class="security-row">
          <div class="security-copy">
            <span class="security-icon"><el-icon><Lock /></el-icon></span>
            <div>
              <strong>
                修改密码
                <el-tag size="small" type="warning" effect="plain" round>暂未实现</el-tag>
              </strong>
              <p>
                后端尚未提供修改密码接口。本入口仅作为后续迭代的预留 UI，不会提交任何修改或伪造成功结果。
              </p>
            </div>
          </div>
          <el-button :icon="Lock" class="security-button" @click="handleChangePassword">
            修改密码
          </el-button>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.settings-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.panel {
  min-width: 0;
  padding: 22px;
  background: #ffffff;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

/* ============ 账号概览 ============ */
.profile-hero {
  position: relative;
  display: flex;
  flex-wrap: wrap;
  gap: 18px;
  align-items: center;
  padding: 26px 26px;
  overflow: hidden;
}

.profile-hero::after {
  position: absolute;
  top: -110px;
  right: -70px;
  width: 260px;
  height: 260px;
  pointer-events: none;
  content: '';
  background: radial-gradient(circle, rgba(99, 102, 241, 0.14), rgba(99, 102, 241, 0) 68%);
  border-radius: 50%;
}

.profile-avatar {
  position: relative;
  z-index: 1;
  display: grid;
  flex-shrink: 0;
  place-items: center;
  width: 68px;
  height: 68px;
  color: #ffffff;
  font-size: 26px;
  font-weight: 700;
  background: linear-gradient(135deg, #4f46e5, #8b5cf6);
  border-radius: 20px;
  box-shadow: 0 14px 28px rgba(79, 70, 229, 0.26);
}

.profile-copy {
  position: relative;
  z-index: 1;
  flex: 1 1 220px;
  min-width: 0;
}

.eyebrow {
  color: var(--brand-500);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 1.4px;
}

.profile-copy h2 {
  margin: 6px 0 6px;
  color: var(--ink-900);
  font-size: 24px;
  font-weight: 700;
  line-height: 1.25;
}

.profile-copy p {
  margin: 0;
  overflow: hidden;
  color: var(--ink-500);
  font-size: 13.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.profile-tags {
  position: relative;
  z-index: 1;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-left: auto;
}

/* ============ 信息卡片 ============ */
.settings-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px;
  align-items: start;
}

.panel-head {
  display: flex;
  gap: 12px;
  align-items: center;
  margin-bottom: 14px;
}

.panel-icon {
  display: grid;
  flex-shrink: 0;
  place-items: center;
  width: 40px;
  height: 40px;
  color: var(--brand-600);
  font-size: 19px;
  background: var(--brand-50);
  border-radius: 12px;
}

.panel-icon.tenant {
  color: #0f766e;
  background: #ecfdf5;
}

.panel-icon.security {
  color: #b45309;
  background: #fffbeb;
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
  line-height: 1.5;
}

.info-list {
  display: flex;
  flex-direction: column;
  padding: 0;
  margin: 0;
}

.info-list div {
  display: flex;
  gap: 16px;
  align-items: baseline;
  justify-content: space-between;
  padding: 13px 0;
  border-bottom: 1px dashed #e8ecf5;
}

.info-list div:last-child {
  border-bottom: none;
}

.info-list dt {
  flex-shrink: 0;
  color: var(--ink-400);
  font-size: 13px;
}

.info-list dd {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  justify-content: flex-end;
  margin: 0;
  color: var(--ink-900);
  font-size: 13.5px;
  font-weight: 500;
  text-align: right;
  word-break: break-word;
}

.info-list code {
  padding: 3px 8px;
  color: var(--brand-600);
  font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', monospace;
  font-size: 12px;
  font-weight: 600;
  background: var(--brand-50);
  border-radius: 7px;
}

.tenant-note {
  padding: 11px 13px;
  margin: 14px 0 0;
  color: #0f766e;
  font-size: 12.5px;
  line-height: 1.7;
  background: #f0fdfa;
  border: 1px solid #ccfbf1;
  border-radius: 12px;
}

/* ============ 账号安全 ============ */
.security-panel {
  grid-column: 1 / -1;
}

.security-row {
  display: flex;
  gap: 16px;
  align-items: center;
  justify-content: space-between;
  padding: 16px;
  background: #fafbff;
  border: 1px solid #eef1fa;
  border-radius: var(--radius-md);
}

.security-copy {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  min-width: 0;
}

.security-icon {
  display: grid;
  flex-shrink: 0;
  place-items: center;
  width: 40px;
  height: 40px;
  color: #b45309;
  font-size: 18px;
  background: #ffffff;
  border: 1px solid #fde68a;
  border-radius: 12px;
}

.security-copy strong {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  color: var(--ink-900);
  font-size: 14px;
  font-weight: 600;
}

.security-copy p {
  margin: 5px 0 0;
  color: var(--ink-500);
  font-size: 12.5px;
  line-height: 1.7;
}

.security-button {
  flex-shrink: 0;
}

@media (max-width: 1000px) {
  .settings-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .panel {
    padding: 18px 16px;
  }

  .profile-hero {
    padding: 20px 18px;
  }

  .profile-avatar {
    width: 56px;
    height: 56px;
    font-size: 22px;
    border-radius: 17px;
  }

  .profile-copy h2 {
    font-size: 21px;
  }

  .profile-tags {
    width: 100%;
    margin-left: 0;
  }

  .security-row {
    flex-direction: column;
    align-items: stretch;
  }

  .security-button {
    width: 100%;
  }
}
</style>
