<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Delete, EditPen, Plus, Refresh, RefreshLeft, Search } from '@element-plus/icons-vue'
import {
  createSubject,
  deleteSubject,
  fetchSubjects,
  updateSubject,
  updateSubjectStatus,
} from '@/api/subjects'
import type { EducationStage, Subject, SubjectPayload, SubjectQuery } from '@/types/api'
import { getErrorMessage } from '@/utils/error'
import {
  GRADE_OPTIONS,
  STAGE_OPTIONS,
  gradeLabel,
  gradeRangeLabel,
  stageLabel,
  stageOption,
} from '@/utils/education'

const STATUS_OPTIONS = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 },
]

interface SubjectForm {
  subjectCode: string
  subjectName: string
  educationStage: EducationStage | ''
  gradeMin: number | null
  gradeMax: number | null
  description: string
  status: number
}

const query = reactive<{
  page: number
  size: number
  keyword: string
  educationStage: '' | EducationStage
  grade: '' | number
  status: '' | 0 | 1
}>({
  page: 1,
  size: 10,
  keyword: '',
  educationStage: '',
  grade: '',
  status: '',
})

const loading = ref(false)
const loadError = ref('')
const list = ref<Subject[]>([])
const total = ref(0)
const deletingId = ref<number | null>(null)
const togglingId = ref<number | null>(null)

const filterGradeOptions = computed(() => {
  if (!query.educationStage) {
    return GRADE_OPTIONS
  }
  const option = stageOption(query.educationStage)
  if (!option) {
    return GRADE_OPTIONS
  }
  return GRADE_OPTIONS.filter(
    (grade) => grade.value >= option.minGrade && grade.value <= option.maxGrade,
  )
})

const hasActiveFilters = computed(
  () =>
    query.keyword.trim() !== '' ||
    query.educationStage !== '' ||
    query.grade !== '' ||
    typeof query.status === 'number',
)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.size)))

let requestSeq = 0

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

function formatGradeRange(row: Subject): string {
  return gradeRangeLabel(row.gradeMin, row.gradeMax)
}

async function loadSubjects() {
  const seq = ++requestSeq
  loading.value = true
  loadError.value = ''
  const params: SubjectQuery = {
    page: query.page,
    size: query.size,
    keyword: query.keyword.trim() || undefined,
    educationStage: query.educationStage || undefined,
    grade: typeof query.grade === 'number' ? query.grade : undefined,
    status: typeof query.status === 'number' ? query.status : undefined,
  }
  try {
    const result = await fetchSubjects(params)
    if (seq !== requestSeq) {
      return
    }
    list.value = result.records
    total.value = result.total
    const maxPage = Math.max(1, Math.ceil(result.total / query.size))
    if (query.page > maxPage) {
      query.page = maxPage
      await loadSubjects()
    }
  } catch (error) {
    if (seq !== requestSeq) {
      return
    }
    list.value = []
    total.value = 0
    loadError.value = getErrorMessage(error, '加载科目列表失败，请稍后重试')
  } finally {
    if (seq === requestSeq) {
      loading.value = false
    }
  }
}

function handleStageFilterChange() {
  if (query.grade !== '') {
    const option = query.educationStage ? stageOption(query.educationStage) : undefined
    if (option && (query.grade < option.minGrade || query.grade > option.maxGrade)) {
      query.grade = ''
    }
  }
  query.page = 1
  void loadSubjects()
}

function handleSearch() {
  query.page = 1
  void loadSubjects()
}

function handleReset() {
  query.keyword = ''
  query.educationStage = ''
  query.grade = ''
  query.status = ''
  query.page = 1
  void loadSubjects()
}

function handleSizeChange() {
  query.page = 1
  void loadSubjects()
}

/* ============================ 新增 / 编辑 ============================ */

const dialog = reactive<{
  visible: boolean
  mode: 'create' | 'edit'
  subjectId: number | null
}>({
  visible: false,
  mode: 'create',
  subjectId: null,
})

const formRef = ref<FormInstance>()
const submitting = ref(false)
const submitError = ref('')

const form = reactive<SubjectForm>({
  subjectCode: '',
  subjectName: '',
  educationStage: 'PRIMARY',
  gradeMin: 1,
  gradeMax: 6,
  description: '',
  status: 1,
})

const formGradeOptions = computed(() => {
  if (!form.educationStage) {
    return GRADE_OPTIONS
  }
  const option = stageOption(form.educationStage)
  if (!option) {
    return GRADE_OPTIONS
  }
  return GRADE_OPTIONS.filter(
    (grade) => grade.value >= option.minGrade && grade.value <= option.maxGrade,
  )
})

function validateGradeMin(
  _rule: unknown,
  _value: number | null,
  callback: (error?: string | Error) => void,
) {
  if (form.gradeMin === null) {
    callback(new Error('请选择最低年级'))
    return
  }
  const option = form.educationStage ? stageOption(form.educationStage) : undefined
  if (option && (form.gradeMin < option.minGrade || form.gradeMin > option.maxGrade)) {
    callback(new Error(`最低年级须在${option.label}范围内`))
    return
  }
  if (form.gradeMax !== null && form.gradeMin > form.gradeMax) {
    callback(new Error('最低年级不能大于最高年级'))
    return
  }
  callback()
}

function validateGradeMax(
  _rule: unknown,
  _value: number | null,
  callback: (error?: string | Error) => void,
) {
  if (form.gradeMax === null) {
    callback(new Error('请选择最高年级'))
    return
  }
  const option = form.educationStage ? stageOption(form.educationStage) : undefined
  if (option && (form.gradeMax < option.minGrade || form.gradeMax > option.maxGrade)) {
    callback(new Error(`最高年级须在${option.label}范围内`))
    return
  }
  if (form.gradeMin !== null && form.gradeMin > form.gradeMax) {
    callback(new Error('最低年级不能大于最高年级'))
    return
  }
  callback()
}

const rules: FormRules<SubjectForm> = {
  subjectCode: [
    { required: true, whitespace: true, message: '请输入科目编码', trigger: 'blur' },
    { max: 64, message: '科目编码长度不能超过 64 个字符', trigger: ['blur', 'change'] },
    {
      pattern: /^[A-Za-z0-9_-]+$/,
      message: '科目编码只能包含字母、数字、下划线和短横线',
      trigger: ['blur', 'change'],
    },
  ],
  subjectName: [
    { required: true, whitespace: true, message: '请输入科目名称', trigger: 'blur' },
    { max: 128, message: '科目名称长度不能超过 128 个字符', trigger: ['blur', 'change'] },
  ],
  educationStage: [{ required: true, message: '请选择学段', trigger: 'change' }],
  gradeMin: [{ validator: validateGradeMin, trigger: 'change' }],
  gradeMax: [{ validator: validateGradeMax, trigger: 'change' }],
  description: [{ max: 500, message: '科目描述长度不能超过 500 个字符', trigger: ['blur', 'change'] }],
}

function emptyForm(): SubjectForm {
  return {
    subjectCode: '',
    subjectName: '',
    educationStage: 'PRIMARY',
    gradeMin: 1,
    gradeMax: 6,
    description: '',
    status: 1,
  }
}

function handleFormStageChange(stage: EducationStage | '') {
  const option = stage ? stageOption(stage) : undefined
  if (option) {
    form.gradeMin = option.minGrade
    form.gradeMax = option.maxGrade
  }
  void nextTick(() => formRef.value?.clearValidate(['gradeMin', 'gradeMax']))
}

function openCreate() {
  Object.assign(form, emptyForm())
  dialog.mode = 'create'
  dialog.subjectId = null
  submitError.value = ''
  dialog.visible = true
  void nextTick(() => formRef.value?.clearValidate())
}

function openEdit(row: Subject) {
  Object.assign(form, {
    subjectCode: row.subjectCode,
    subjectName: row.subjectName,
    educationStage: row.educationStage,
    gradeMin: row.gradeMin,
    gradeMax: row.gradeMax,
    description: row.description ?? '',
    status: row.status,
  })
  dialog.mode = 'edit'
  dialog.subjectId = row.id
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

function buildPayload(): SubjectPayload | null {
  if (!form.educationStage || form.gradeMin === null || form.gradeMax === null) {
    return null
  }
  return {
    subjectCode: form.subjectCode.trim(),
    subjectName: form.subjectName.trim(),
    educationStage: form.educationStage,
    gradeMin: form.gradeMin,
    gradeMax: form.gradeMax,
    description: trimToNull(form.description),
    status: form.status,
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
  const payload = buildPayload()
  if (!payload) {
    return
  }
  submitting.value = true
  const isCreate = dialog.mode === 'create'
  try {
    if (isCreate) {
      await createSubject(payload)
      ElMessage.success('新增科目成功')
    } else if (dialog.subjectId !== null) {
      await updateSubject(dialog.subjectId, payload)
      ElMessage.success('更新科目成功')
    }
    dialog.visible = false
    if (isCreate) {
      query.page = 1
    }
    await loadSubjects()
  } catch (error) {
    submitError.value = getErrorMessage(error, '保存失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

/* ============================ 启停 / 删除 ============================ */

async function handleStatusChange(row: Subject, value: string | number | boolean) {
  const nextStatus = Number(value)
  if (nextStatus !== 0 && nextStatus !== 1) {
    return
  }
  togglingId.value = row.id
  try {
    const updated = await updateSubjectStatus(row.id, nextStatus)
    row.status = updated.status
    ElMessage.success(nextStatus === 1 ? `已启用科目「${row.subjectName}」` : `已停用科目「${row.subjectName}」`)
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '状态更新失败，请稍后重试'))
    await loadSubjects()
  } finally {
    togglingId.value = null
  }
}

async function handleDelete(row: Subject) {
  try {
    await ElMessageBox.confirm(
      `确定删除科目「${row.subjectName}」（编码 ${row.subjectCode}）吗？删除后不可恢复；若科目下存在知识点将无法删除。`,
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
    await deleteSubject(row.id)
    ElMessage.success('删除成功')
    if (list.value.length === 1 && query.page > 1) {
      query.page -= 1
    }
    await loadSubjects()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '删除失败，请稍后重试'))
  } finally {
    deletingId.value = null
  }
}

onMounted(() => {
  void loadSubjects()
})
</script>

<template>
  <div class="subject-page">
    <!-- 筛选与操作 -->
    <section class="panel filter-panel">
      <div class="filter-bar">
        <div class="filter-fields">
          <el-input
            v-model="query.keyword"
            class="filter-keyword"
            placeholder="科目编码 / 名称 / 描述"
            :prefix-icon="Search"
            clearable
            maxlength="64"
            aria-label="科目关键字"
            @keyup.enter="handleSearch"
            @clear="handleSearch"
          />
          <el-select
            v-model="query.educationStage"
            class="filter-select"
            placeholder="全部学段"
            clearable
            aria-label="学段筛选"
            @change="handleStageFilterChange"
          >
            <el-option
              v-for="stage in STAGE_OPTIONS"
              :key="stage.value"
              :label="stage.label"
              :value="stage.value"
            />
          </el-select>
          <el-select
            v-model="query.grade"
            class="filter-select"
            placeholder="全部年级"
            clearable
            aria-label="年级筛选"
            @change="handleSearch"
          >
            <el-option
              v-for="grade in filterGradeOptions"
              :key="grade.value"
              :label="grade.label"
              :value="grade.value"
            />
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
        <el-button
          type="primary"
          :icon="Plus"
          class="create-button"
          data-testid="subject-create-btn"
          @click="openCreate"
        >
          新增科目
        </el-button>
      </div>
    </section>

    <!-- 列表 -->
    <section class="panel table-panel">
      <header class="panel-head">
        <div>
          <h3>科目列表</h3>
          <p>共 {{ total }} 个科目 · 数据来自后端 /api/subjects（仅当前登录租户）</p>
        </div>
        <el-button
          :icon="Refresh"
          circle
          :loading="loading"
          aria-label="刷新科目列表"
          title="刷新"
          @click="loadSubjects"
        />
      </header>

      <div v-if="loadError && !list.length" class="state-block error-state" role="alert">
        <strong>科目列表加载失败</strong>
        <p>{{ loadError }}</p>
        <el-button type="primary" :icon="Refresh" @click="loadSubjects">重新加载</el-button>
      </div>

      <template v-else>
        <div class="table-scroll">
          <el-table
            v-loading="loading"
            :data="list"
            class="subject-table"
            row-key="id"
            element-loading-text="正在加载科目列表…"
          >
            <el-table-column label="科目编码" width="132">
              <template #default="{ row }">
                <span class="subject-code">{{ row.subjectCode }}</span>
              </template>
            </el-table-column>
            <el-table-column label="科目名称" min-width="190">
              <template #default="{ row }">
                <div class="name-cell">
                  <span class="subject-avatar" aria-hidden="true">{{ row.subjectName?.charAt(0) || '科' }}</span>
                  <div class="name-text">
                    <strong>{{ row.subjectName }}</strong>
                    <small v-if="row.description" :title="row.description">{{ row.description }}</small>
                    <small v-else>暂无描述</small>
                  </div>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="学段" width="96">
              <template #default="{ row }">
                <el-tag effect="plain" round size="small">{{ stageLabel(row.educationStage) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="适用年级" width="160">
              <template #default="{ row }">
                <div class="grade-cell">
                  <span>{{ formatGradeRange(row) }}</span>
                  <small>{{ row.gradeMin }} - {{ row.gradeMax }} 年级</small>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="120">
              <template #default="{ row }">
                <div class="status-cell">
                  <el-switch
                    :model-value="row.status"
                    :active-value="1"
                    :inactive-value="0"
                    :loading="togglingId === row.id"
                    :aria-label="`切换科目 ${row.subjectName} 状态`"
                    @change="(value: string | number | boolean) => handleStatusChange(row, value)"
                  />
                  <span :class="row.status === 1 ? 'status-on' : 'status-off'">
                    {{ row.status === 1 ? '启用' : '停用' }}
                  </span>
                </div>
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
                      ? '正在加载科目列表…'
                      : hasActiveFilters
                        ? '未找到符合条件的科目'
                        : '暂无科目，先创建一个教学科目吧'
                  "
                >
                  <el-button v-if="!loading && hasActiveFilters" @click="handleReset">
                    清空筛选条件
                  </el-button>
                  <el-button
                    v-else-if="!loading"
                    type="primary"
                    :icon="Plus"
                    data-testid="subject-empty-create-btn"
                    @click="openCreate"
                  >
                    新增第一个科目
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
            @current-change="loadSubjects"
            @size-change="handleSizeChange"
          />
        </footer>
      </template>
    </section>

    <!-- 新增 / 编辑弹窗 -->
    <el-dialog
      v-model="dialog.visible"
      :title="dialog.mode === 'create' ? '新增科目' : '编辑科目'"
      width="min(640px, 94vw)"
      top="6vh"
      append-to-body
      :close-on-click-modal="false"
      :close-on-press-escape="!submitting"
      :show-close="!submitting"
      class="subject-dialog"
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
        class="subject-form"
        @submit.prevent
      >
        <div class="form-grid">
          <el-form-item label="科目编码" prop="subjectCode">
            <el-input v-model="form.subjectCode" placeholder="如 MATH" maxlength="64" />
          </el-form-item>
          <el-form-item label="科目名称" prop="subjectName">
            <el-input v-model="form.subjectName" placeholder="如 数学" maxlength="128" />
          </el-form-item>
          <el-form-item label="学段" prop="educationStage">
            <el-select
              v-model="form.educationStage"
              placeholder="请选择学段"
              class="full-width"
              @change="handleFormStageChange"
            >
              <el-option
                v-for="stage in STAGE_OPTIONS"
                :key="stage.value"
                :label="`${stage.label}（${stage.minGrade}-${stage.maxGrade} 年级）`"
                :value="stage.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="状态" prop="status">
            <el-radio-group v-model="form.status">
              <el-radio-button :value="1">启用</el-radio-button>
              <el-radio-button :value="0">停用</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="最低年级" prop="gradeMin">
            <el-select v-model="form.gradeMin" placeholder="请选择最低年级" class="full-width">
              <el-option
                v-for="grade in formGradeOptions"
                :key="grade.value"
                :label="`${grade.label}（${grade.value}）`"
                :value="grade.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="最高年级" prop="gradeMax">
            <el-select v-model="form.gradeMax" placeholder="请选择最高年级" class="full-width">
              <el-option
                v-for="grade in formGradeOptions"
                :key="grade.value"
                :label="`${grade.label}（${grade.value}）`"
                :value="grade.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="科目描述" prop="description" class="form-item-full">
            <el-input
              v-model="form.description"
              type="textarea"
              :rows="3"
              placeholder="选填，最多 500 字"
              maxlength="500"
              show-word-limit
            />
          </el-form-item>
        </div>
        <p class="form-hint">
          提示：学段决定可选年级范围（小学 {{ gradeLabel(1) }}至{{ gradeLabel(6) }}、初中
          {{ gradeLabel(7) }}至{{ gradeLabel(9) }}、高中 {{ gradeLabel(10) }}至{{ gradeLabel(12) }}）。
        </p>
      </el-form>

      <template #footer>
        <div class="dialog-footer">
          <el-button :disabled="submitting" @click="dialog.visible = false">取消</el-button>
          <el-button
            type="primary"
            :loading="submitting"
            data-testid="subject-submit-btn"
            @click="handleSubmit"
          >
            {{ dialog.mode === 'create' ? '确认新增' : '保存修改' }}
          </el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.subject-page {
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
  width: 220px;
}

.filter-select {
  width: 132px;
}

.filter-status {
  width: 116px;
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

.subject-table {
  min-width: 980px;
  --el-table-border-color: #eef2f7;
  --el-table-header-bg-color: #f8f9fc;
  --el-table-header-text-color: #64748b;
  --el-table-row-hover-bg-color: #fafbff;
  --el-table-bg-color: transparent;
  --el-table-tr-bg-color: transparent;
}

.subject-table :deep(th.el-table__cell) {
  font-size: 12px;
  font-weight: 600;
}

.subject-table :deep(td.el-table__cell) {
  color: var(--ink-700);
  font-size: 13px;
}

.subject-table :deep(.el-table__empty-block) {
  min-height: 240px;
}

.subject-code {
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

.subject-avatar {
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
  color: var(--ink-900);
  font-size: 13.5px;
  font-weight: 600;
}

.name-text small {
  overflow: hidden;
  max-width: 300px;
  color: var(--ink-400);
  font-size: 11.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.grade-cell {
  display: flex;
  flex-direction: column;
  line-height: 1.4;
}

.grade-cell small {
  color: var(--ink-400);
  font-size: 11.5px;
}

.status-cell {
  display: flex;
  gap: 8px;
  align-items: center;
}

.status-on {
  color: var(--success-600);
  font-size: 12.5px;
  font-weight: 600;
}

.status-off {
  color: var(--ink-400);
  font-size: 12.5px;
  font-weight: 600;
}

.empty-state {
  padding: 12px 0;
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

.subject-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.subject-form :deep(.el-form-item__label) {
  padding-bottom: 6px;
  color: var(--ink-700);
  font-size: 13px;
  font-weight: 600;
  line-height: 1.2;
}

.subject-form :deep(.el-select__wrapper),
.subject-form :deep(.el-input__wrapper) {
  border-radius: 10px;
}

.form-hint {
  margin: 0;
  color: var(--ink-400);
  font-size: 12px;
  line-height: 1.6;
}

.dialog-footer {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
}

.dialog-footer :deep(.el-button + .el-button) {
  margin-left: 0;
}

:global(.subject-dialog) {
  border-radius: 18px;
}

:global(.subject-dialog .el-dialog__header) {
  padding: 20px 22px 8px;
}

:global(.subject-dialog .el-dialog__title) {
  color: var(--ink-900);
  font-size: 17px;
  font-weight: 700;
}

:global(.subject-dialog .el-dialog__body) {
  max-height: 68vh;
  padding: 10px 22px 4px;
  overflow-y: auto;
}

:global(.subject-dialog .el-dialog__footer) {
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

  .filter-select,
  .filter-status {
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
