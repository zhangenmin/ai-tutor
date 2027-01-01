<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Delete, EditPen, Plus, Refresh, RefreshLeft, Search } from '@element-plus/icons-vue'
import {
  createStudent,
  deleteStudent,
  fetchStudents,
  updateStudent,
} from '@/api/students'
import type { Student, StudentPayload, StudentQuery } from '@/types/api'
import { getErrorMessage } from '@/utils/error'

const GRADE_OPTIONS = [
  '一年级',
  '二年级',
  '三年级',
  '四年级',
  '五年级',
  '六年级',
  '初一',
  '初二',
  '初三',
  '高一',
  '高二',
  '高三',
]

const GENDER_OPTIONS = [
  { label: '未知', value: 0 },
  { label: '男', value: 1 },
  { label: '女', value: 2 },
]

const STATUS_OPTIONS = [
  { label: '在读', value: 1 },
  { label: '归档', value: 0 },
]

interface StudentForm {
  studentNo: string
  name: string
  nickname: string
  gender: number
  birthDate: string
  grade: string
  school: string
  avatarUrl: string
  guardianName: string
  guardianPhone: string
  status: number
  remark: string
  userIdInput: string
}

const query = reactive<{
  page: number
  size: number
  keyword: string
  grade: string
  status: '' | 0 | 1
}>({
  page: 1,
  size: 10,
  keyword: '',
  grade: '',
  status: '',
})

const loading = ref(false)
const loadError = ref('')
const list = ref<Student[]>([])
const total = ref(0)
const deletingId = ref<number | null>(null)

const hasActiveFilters = computed(
  () => query.keyword.trim() !== '' || Boolean(query.grade) || typeof query.status === 'number',
)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.size)))

let requestSeq = 0

function formatGender(gender: number | undefined): string {
  return GENDER_OPTIONS.find((item) => item.value === gender)?.label ?? '未知'
}

function formatStatus(status: number | undefined): string {
  return status === 0 ? '归档' : '在读'
}

const dateTimeFormatter = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
})

function formatDateTime(value?: string): string {
  if (!value) {
    return '—'
  }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return '—'
  }
  return dateTimeFormatter.format(date)
}

function toLocalDateString(date: Date): string {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

async function loadStudents() {
  const seq = ++requestSeq
  loading.value = true
  loadError.value = ''
  const params: StudentQuery = {
    page: query.page,
    size: query.size,
    keyword: query.keyword.trim() || undefined,
    grade: query.grade || undefined,
    status: typeof query.status === 'number' ? query.status : undefined,
  }
  try {
    const result = await fetchStudents(params)
    if (seq !== requestSeq) {
      return
    }
    list.value = result.records
    total.value = result.total
    // 当前页超出总页数（如删除了最后一页的最后一条）时回退到最后一页
    const maxPage = Math.max(1, Math.ceil(result.total / query.size))
    if (query.page > maxPage) {
      query.page = maxPage
      await loadStudents()
    }
  } catch (error) {
    if (seq !== requestSeq) {
      return
    }
    list.value = []
    total.value = 0
    loadError.value = getErrorMessage(error, '加载学生列表失败，请稍后重试')
  } finally {
    if (seq === requestSeq) {
      loading.value = false
    }
  }
}

function handleSearch() {
  query.page = 1
  void loadStudents()
}

function handleReset() {
  query.keyword = ''
  query.grade = ''
  query.status = ''
  query.page = 1
  void loadStudents()
}

function handleSizeChange() {
  query.page = 1
  void loadStudents()
}

/* ============================ 新增 / 编辑 ============================ */

const dialog = reactive<{
  visible: boolean
  mode: 'create' | 'edit'
  studentId: number | null
}>({
  visible: false,
  mode: 'create',
  studentId: null,
})

const formRef = ref<FormInstance>()
const submitting = ref(false)
const submitError = ref('')

function emptyForm(): StudentForm {
  return {
    studentNo: '',
    name: '',
    nickname: '',
    gender: 0,
    birthDate: '',
    grade: '',
    school: '',
    avatarUrl: '',
    guardianName: '',
    guardianPhone: '',
    status: 1,
    remark: '',
    userIdInput: '',
  }
}

const form = reactive<StudentForm>(emptyForm())

function validateBirthDate(
  _rule: unknown,
  value: string,
  callback: (error?: string | Error) => void,
) {
  if (!value) {
    callback()
    return
  }
  // 后端约束 @Past：出生日期必须严格早于今天；value 为 YYYY-MM-DD，可直接按字典序比较
  if (value >= toLocalDateString(new Date())) {
    callback(new Error('出生日期必须早于今天'))
    return
  }
  callback()
}

const rules: FormRules<StudentForm> = {
  studentNo: [
    { required: true, whitespace: true, message: '请输入学号', trigger: 'blur' },
    { max: 32, message: '学号长度不能超过 32 个字符', trigger: ['blur', 'change'] },
  ],
  name: [
    { required: true, whitespace: true, message: '请输入学生姓名', trigger: 'blur' },
    { max: 64, message: '姓名长度不能超过 64 个字符', trigger: ['blur', 'change'] },
  ],
  nickname: [{ max: 64, message: '昵称长度不能超过 64 个字符', trigger: ['blur', 'change'] }],
  birthDate: [{ validator: validateBirthDate, trigger: 'change' }],
  grade: [{ max: 32, message: '年级长度不能超过 32 个字符', trigger: ['blur', 'change'] }],
  school: [{ max: 128, message: '学校名称长度不能超过 128 个字符', trigger: ['blur', 'change'] }],
  guardianName: [
    { max: 64, message: '监护人姓名长度不能超过 64 个字符', trigger: ['blur', 'change'] },
  ],
  guardianPhone: [
    { max: 32, message: '监护人电话长度不能超过 32 个字符', trigger: ['blur', 'change'] },
  ],
  remark: [{ max: 500, message: '备注长度不能超过 500 个字符', trigger: ['blur', 'change'] }],
  userIdInput: [
    {
      validator: (_rule, value: string, callback) => {
        if (value && !/^[1-9]\d*$/.test(value.trim())) {
          callback(new Error('关联账号 ID 必须为正整数'))
          return
        }
        callback()
      },
      trigger: ['blur', 'change'],
    },
  ],
}

function disableFutureDate(date: Date): boolean {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return date.getTime() >= today.getTime()
}

function openCreate() {
  Object.assign(form, emptyForm())
  dialog.mode = 'create'
  dialog.studentId = null
  submitError.value = ''
  dialog.visible = true
  void nextTick(() => formRef.value?.clearValidate())
}

function openEdit(row: Student) {
  Object.assign(form, {
    ...emptyForm(),
    studentNo: row.studentNo,
    name: row.name,
    nickname: row.nickname ?? '',
    gender: row.gender ?? 0,
    birthDate: row.birthDate ?? '',
    grade: row.grade ?? '',
    school: row.school ?? '',
    // 头像地址暂不在表单中展示，编辑时原样带回，避免全量更新时被清空
    avatarUrl: row.avatarUrl ?? '',
    guardianName: row.guardianName ?? '',
    guardianPhone: row.guardianPhone ?? '',
    status: row.status ?? 1,
    remark: row.remark ?? '',
    userIdInput: row.userId ? String(row.userId) : '',
  })
  dialog.mode = 'edit'
  dialog.studentId = row.id
  submitError.value = ''
  dialog.visible = true
  void nextTick(() => formRef.value?.clearValidate())
}

function resetDialogState() {
  Object.assign(form, emptyForm())
  submitError.value = ''
}

function trimToNull(value: string): string | null {
  const trimmed = value.trim()
  return trimmed === '' ? null : trimmed
}

function buildPayload(): StudentPayload {
  return {
    studentNo: form.studentNo.trim(),
    name: form.name.trim(),
    nickname: trimToNull(form.nickname),
    gender: form.gender,
    birthDate: form.birthDate || null,
    grade: trimToNull(form.grade),
    school: trimToNull(form.school),
    avatarUrl: trimToNull(form.avatarUrl),
    guardianName: trimToNull(form.guardianName),
    guardianPhone: trimToNull(form.guardianPhone),
    status: form.status,
    remark: trimToNull(form.remark),
    userId: form.userIdInput.trim() ? Number(form.userIdInput.trim()) : null,
  }
}

async function handleSubmit() {
  if (!formRef.value || submitting.value) {
    return
  }
  submitError.value = ''
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  submitting.value = true
  const isCreate = dialog.mode === 'create'
  try {
    const payload = buildPayload()
    if (isCreate) {
      await createStudent(payload)
      ElMessage.success('新增学生成功')
    } else if (dialog.studentId !== null) {
      await updateStudent(dialog.studentId, payload)
      ElMessage.success('更新学生成功')
    }
    dialog.visible = false
    if (isCreate) {
      // 列表按创建时间倒序，新增后回到第一页以便看到新记录
      query.page = 1
    }
    await loadStudents()
  } catch (error) {
    submitError.value = getErrorMessage(error, '保存失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

/* ============================ 删除 ============================ */

async function handleDelete(row: Student) {
  try {
    await ElMessageBox.confirm(
      `确定删除学生「${row.name}」（学号 ${row.studentNo}）吗？删除后该学生将不再出现在学生档案中。`,
      '删除确认',
      {
        type: 'warning',
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger',
      },
    )
  } catch {
    return
  }
  deletingId.value = row.id
  try {
    await deleteStudent(row.id)
    ElMessage.success('删除成功')
    if (list.value.length === 1 && query.page > 1) {
      query.page -= 1
    }
    await loadStudents()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '删除失败，请稍后重试'))
  } finally {
    deletingId.value = null
  }
}

onMounted(() => {
  void loadStudents()
})
</script>

<template>
  <div class="student-page">
    <!-- 筛选与操作 -->
    <section class="panel filter-panel">
      <div class="filter-bar">
        <div class="filter-fields">
          <el-input
            v-model="query.keyword"
            class="filter-keyword"
            placeholder="姓名 / 学号 / 监护人电话"
            :prefix-icon="Search"
            clearable
            maxlength="64"
            aria-label="姓名关键词"
            @keyup.enter="handleSearch"
            @clear="handleSearch"
          />
          <el-select
            v-model="query.grade"
            class="filter-select"
            placeholder="全部年级"
            clearable
            filterable
            aria-label="年级筛选"
            @change="handleSearch"
          >
            <el-option v-for="grade in GRADE_OPTIONS" :key="grade" :label="grade" :value="grade" />
          </el-select>
          <el-select
            v-model="query.status"
            class="filter-select filter-status"
            placeholder="全部状态"
            clearable
            aria-label="状态筛选"
            @change="handleSearch"
          >
            <el-option
              v-for="option in STATUS_OPTIONS"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
          <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
          <el-button :icon="RefreshLeft" @click="handleReset">重置</el-button>
        </div>
        <el-button type="primary" :icon="Plus" class="create-button" @click="openCreate">
          新增学生
        </el-button>
      </div>
    </section>

    <!-- 列表 -->
    <section class="panel table-panel">
      <header class="panel-head">
        <div>
          <h3>学生列表</h3>
          <p>共 {{ total }} 名学生 · 数据来自后端 /api/students（仅当前登录租户）</p>
        </div>
        <el-button
          :icon="Refresh"
          circle
          :loading="loading"
          aria-label="刷新学生列表"
          title="刷新"
          @click="loadStudents"
        />
      </header>

      <div v-if="loadError && !list.length" class="state-block error-state" role="alert">
        <strong>学生列表加载失败</strong>
        <p>{{ loadError }}</p>
        <el-button type="primary" :icon="Refresh" @click="loadStudents">重新加载</el-button>
      </div>

      <template v-else>
        <div class="table-scroll">
          <el-table
            v-loading="loading"
            :data="list"
            class="student-table"
            row-key="id"
            element-loading-text="正在加载学生列表…"
          >
            <el-table-column label="学号" width="132">
              <template #default="{ row }">
                <span class="student-no">{{ row.studentNo }}</span>
              </template>
            </el-table-column>
            <el-table-column label="学生" min-width="150">
              <template #default="{ row }">
                <div class="name-cell">
                  <span class="student-avatar" aria-hidden="true">{{ row.name?.charAt(0) || '学' }}</span>
                  <div class="name-text">
                    <strong>{{ row.name }}</strong>
                    <small v-if="row.nickname">{{ row.nickname }}</small>
                  </div>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="性别" width="72">
              <template #default="{ row }">{{ formatGender(row.gender) }}</template>
            </el-table-column>
            <el-table-column label="年级" width="88">
              <template #default="{ row }">{{ row.grade || '—' }}</template>
            </el-table-column>
            <el-table-column label="学校" min-width="150" show-overflow-tooltip>
              <template #default="{ row }">{{ row.school || '—' }}</template>
            </el-table-column>
            <el-table-column label="监护人" min-width="150">
              <template #default="{ row }">
                <div v-if="row.guardianName || row.guardianPhone" class="guardian-cell">
                  <span>{{ row.guardianName || '—' }}</span>
                  <small>{{ row.guardianPhone || '未填写电话' }}</small>
                </div>
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="88">
              <template #default="{ row }">
                <el-tag :type="row.status === 0 ? 'info' : 'success'" effect="light" round size="small">
                  {{ formatStatus(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="登录账号" width="110">
              <template #default="{ row }">
                <span v-if="row.userId" class="student-no">#{{ row.userId }}</span>
                <span v-else class="muted-account">未绑定</span>
              </template>
            </el-table-column>
            <el-table-column label="更新时间" width="150">
              <template #default="{ row }">{{ formatDateTime(row.updatedAt) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="132" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" :icon="EditPen" @click="openEdit(row)">编辑</el-button>
                <el-button
                  link
                  type="danger"
                  :icon="Delete"
                  :loading="deletingId === row.id"
                  @click="handleDelete(row)"
                >
                  删除
                </el-button>
              </template>
            </el-table-column>

            <template #empty>
              <div class="empty-state">
                <el-empty
                  :image-size="92"
                  :description="
                    loading
                      ? '正在加载学生列表…'
                      : hasActiveFilters
                        ? '未找到符合条件的学生'
                        : '暂无学生档案'
                  "
                >
                  <el-button v-if="!loading && hasActiveFilters" @click="handleReset">
                    清空筛选条件
                  </el-button>
                  <el-button v-else-if="!loading" type="primary" :icon="Plus" @click="openCreate">
                    新增第一个学生
                  </el-button>
                </el-empty>
              </div>
            </template>
          </el-table>
        </div>

        <footer class="table-footer">
          <span class="page-summary">第 {{ query.page }} / {{ totalPages }} 页 · 每页 {{ query.size }} 条</span>
          <el-pagination
            v-model:current-page="query.page"
            v-model:page-size="query.size"
            :total="total"
            :page-sizes="[10, 20, 50]"
            layout="sizes, prev, pager, next, jumper"
            background
            @current-change="loadStudents"
            @size-change="handleSizeChange"
          />
        </footer>
      </template>
    </section>

    <!-- 新增 / 编辑弹窗 -->
    <el-dialog
      v-model="dialog.visible"
      :title="dialog.mode === 'create' ? '新增学生' : '编辑学生'"
      width="min(680px, 94vw)"
      top="6vh"
      append-to-body
      :close-on-click-modal="false"
      :close-on-press-escape="!submitting"
      :show-close="!submitting"
      class="student-dialog"
      @closed="resetDialogState"
    >
      <el-alert
        v-if="submitError"
        :title="submitError"
        type="error"
        show-icon
        :closable="false"
        class="submit-alert"
      />

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="student-form"
        @submit.prevent
      >
        <div class="form-grid">
          <el-form-item label="学号" prop="studentNo">
            <el-input v-model="form.studentNo" placeholder="如 S20260002" maxlength="32" />
          </el-form-item>
          <el-form-item label="姓名" prop="name">
            <el-input v-model="form.name" placeholder="请输入学生姓名" maxlength="64" />
          </el-form-item>
          <el-form-item label="昵称" prop="nickname">
            <el-input v-model="form.nickname" placeholder="选填" maxlength="64" />
          </el-form-item>
          <el-form-item label="性别" prop="gender">
            <el-select v-model="form.gender" placeholder="请选择性别" class="full-width">
              <el-option
                v-for="option in GENDER_OPTIONS"
                :key="option.value"
                :label="option.label"
                :value="option.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="出生日期" prop="birthDate">
            <el-date-picker
              v-model="form.birthDate"
              type="date"
              value-format="YYYY-MM-DD"
              format="YYYY-MM-DD"
              placeholder="请选择出生日期"
              :disabled-date="disableFutureDate"
              class="full-width"
            />
          </el-form-item>
          <el-form-item label="年级" prop="grade">
            <el-select
              v-model="form.grade"
              placeholder="选择或输入年级"
              filterable
              allow-create
              default-first-option
              clearable
              class="full-width"
            >
              <el-option v-for="grade in GRADE_OPTIONS" :key="grade" :label="grade" :value="grade" />
            </el-select>
          </el-form-item>
          <el-form-item label="就读学校" prop="school">
            <el-input v-model="form.school" placeholder="请输入就读学校" maxlength="128" />
          </el-form-item>
          <el-form-item label="状态" prop="status">
            <el-radio-group v-model="form.status">
              <el-radio-button :value="1">在读</el-radio-button>
              <el-radio-button :value="0">归档</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="关联登录账号 ID" prop="userIdInput">
            <el-input
              v-model="form.userIdInput"
              placeholder="选填；填写同租户 STUDENT 角色账号 ID"
              maxlength="19"
              clearable
              data-testid="student-user-id-input"
            />
            <p class="field-hint">学生登录后通过该账号关联本人档案查看与提交作业；留空表示不绑定或解除绑定。</p>
          </el-form-item>
          <el-form-item label="监护人姓名" prop="guardianName">
            <el-input v-model="form.guardianName" placeholder="请输入监护人姓名" maxlength="64" />
          </el-form-item>
          <el-form-item label="监护人电话" prop="guardianPhone">
            <el-input v-model="form.guardianPhone" placeholder="请输入监护人电话" maxlength="32" />
          </el-form-item>
          <el-form-item label="备注" prop="remark" class="form-item-full">
            <el-input
              v-model="form.remark"
              type="textarea"
              :rows="3"
              placeholder="选填，最多 500 字"
              maxlength="500"
              show-word-limit
            />
          </el-form-item>
        </div>
      </el-form>

      <template #footer>
        <div class="dialog-footer">
          <el-button :disabled="submitting" @click="dialog.visible = false">取消</el-button>
          <el-button type="primary" :loading="submitting" @click="handleSubmit">
            {{ dialog.mode === 'create' ? '确认新增' : '保存修改' }}
          </el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.student-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.panel {
  min-width: 0;
  padding: 20px 22px;
  background: #ffffff;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

/* ============ 筛选区 ============ */
.filter-panel {
  padding: 16px 20px;
}

.filter-bar {
  display: flex;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
}

.filter-fields {
  display: flex;
  flex: 1;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  min-width: 0;
}

.filter-fields :deep(.el-button + .el-button) {
  margin-left: 0;
}

.filter-keyword {
  width: 240px;
}

.filter-select {
  width: 136px;
}

.create-button {
  flex-shrink: 0;
}

/* ============ 表格区 ============ */
.table-panel {
  padding-bottom: 16px;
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

.table-scroll {
  width: 100%;
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
  border: 1px solid #eef2f7;
  border-radius: 14px;
}

.student-table {
  min-width: 1080px;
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

.student-table :deep(.el-table__empty-block) {
  min-height: 240px;
}

.student-no {
  color: var(--ink-700);
  font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', monospace;
  font-size: 12.5px;
  font-weight: 600;
}

.name-cell {
  display: flex;
  gap: 10px;
  align-items: center;
  min-width: 0;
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

.name-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.35;
}

.name-text strong {
  overflow: hidden;
  color: var(--ink-900);
  font-size: 13.5px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.name-text small {
  color: var(--ink-400);
  font-size: 11.5px;
}

.guardian-cell {
  display: flex;
  flex-direction: column;
  line-height: 1.4;
}

.guardian-cell small {
  color: var(--ink-400);
  font-size: 11.5px;
}

.empty-state {
  padding: 12px 0;
}

.muted-account {
  color: var(--ink-400);
  font-size: 12px;
}

.field-hint {
  margin: 4px 0 0;
  color: var(--ink-400);
  font-size: 11.5px;
  line-height: 1.5;
}

.state-block {
  padding: 20px 16px 28px;
  text-align: center;
}

.error-state strong {
  color: var(--ink-900);
  font-size: 15px;
}

.error-state p {
  margin: 6px 0 16px;
  color: var(--danger-600);
  font-size: 13px;
}

.table-footer {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
  padding-top: 16px;
}

.page-summary {
  color: var(--ink-400);
  font-size: 12px;
}

.table-footer :deep(.el-pagination.is-background .el-pager li:not(.is-disabled).is-active) {
  background: var(--brand-600);
}

/* ============ 弹窗表单 ============ */
.submit-alert {
  margin-bottom: 16px;
  border-radius: 10px;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 18px;
}

.form-item-full {
  grid-column: 1 / -1;
}

.full-width {
  width: 100%;
}

.student-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.student-form :deep(.el-form-item__label) {
  padding-bottom: 6px;
  color: var(--ink-700);
  font-size: 13px;
  font-weight: 600;
  line-height: 1.2;
}

.student-form :deep(.el-select__wrapper),
.student-form :deep(.el-input__wrapper) {
  border-radius: 10px;
}

.dialog-footer {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
}

.dialog-footer :deep(.el-button + .el-button) {
  margin-left: 0;
}

:global(.student-dialog) {
  border-radius: 18px;
}

:global(.student-dialog .el-dialog__header) {
  padding: 20px 22px 8px;
}

:global(.student-dialog .el-dialog__title) {
  color: var(--ink-900);
  font-size: 17px;
  font-weight: 700;
}

:global(.student-dialog .el-dialog__body) {
  max-height: 68vh;
  padding: 10px 22px 4px;
  overflow-y: auto;
}

:global(.student-dialog .el-dialog__footer) {
  padding: 12px 22px 20px;
}

/* ============ 响应式 ============ */
@media (max-width: 760px) {
  .panel {
    padding: 16px;
  }

  .filter-panel {
    padding: 14px;
  }

  .filter-bar {
    flex-direction: column;
    align-items: stretch;
  }

  .filter-fields {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .filter-keyword {
    grid-column: 1 / -1;
    width: 100%;
  }

  .filter-select {
    width: 100%;
  }

  .filter-fields :deep(.el-button) {
    width: 100%;
  }

  .create-button {
    width: 100%;
  }

  .table-footer {
    flex-direction: column;
    align-items: stretch;
  }

  .page-summary {
    text-align: center;
  }

  .table-footer :deep(.el-pagination) {
    flex-wrap: wrap;
    justify-content: center;
    row-gap: 8px;
  }

  .table-footer :deep(.el-pagination__sizes),
  .table-footer :deep(.el-pagination__jump) {
    display: none;
  }

  .form-grid {
    grid-template-columns: 1fr;
  }
}
</style>
