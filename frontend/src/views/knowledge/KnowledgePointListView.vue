<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  ArrowRight,
  Delete,
  EditPen,
  FolderAdd,
  Plus,
  Refresh,
  RefreshLeft,
  Search,
} from '@element-plus/icons-vue'
import { fetchSubjectOptions } from '@/api/subjects'
import {
  createKnowledgePoint,
  deleteKnowledgePoint,
  fetchKnowledgePointTree,
  moveKnowledgePoint,
  updateKnowledgePoint,
} from '@/api/knowledgePoints'
import type {
  KnowledgePoint,
  KnowledgePointCreatePayload,
  KnowledgePointNode,
  KnowledgePointUpdatePayload,
  Subject,
} from '@/types/api'
import { getErrorMessage } from '@/utils/error'
import {
  DIFFICULTY_OPTIONS,
  GRADE_OPTIONS,
  difficultyLabel,
  difficultyTagType,
  gradeLabel,
  gradeRangeLabel,
} from '@/utils/education'

const router = useRouter()

const STATUS_OPTIONS = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 },
]

/* ============================ 科目与筛选 ============================ */

const subjects = ref<Subject[]>([])
const subjectLoading = ref(false)
const subjectError = ref('')
const selectedSubjectId = ref<number | null>(null)

const filters = reactive<{
  grade: '' | number
  status: '' | 0 | 1
  keyword: string
}>({
  grade: '',
  status: '',
  keyword: '',
})

const loading = ref(false)
const loadError = ref('')
const tree = ref<KnowledgePointNode[]>([])
const tableKey = ref(0)
const deletingId = ref<number | null>(null)

const selectedSubject = computed(
  () => subjects.value.find((item) => item.id === selectedSubjectId.value) ?? null,
)

/** 当前科目可选年级范围（受科目 gradeMin..gradeMax 限制） */
const subjectGradeOptions = computed(() => {
  const subject = selectedSubject.value
  if (!subject) {
    return []
  }
  return GRADE_OPTIONS.filter(
    (grade) => grade.value >= subject.gradeMin && grade.value <= subject.gradeMax,
  )
})

const hasActiveFilters = computed(
  () => filters.keyword.trim() !== '' || filters.grade !== '' || typeof filters.status === 'number',
)

function formatDateTime(value?: string): string {
  if (!value) {
    return '—'
  }
  return value.replace('T', ' ').slice(0, 16)
}

async function loadSubjects() {
  subjectLoading.value = true
  subjectError.value = ''
  try {
    const options = await fetchSubjectOptions()
    subjects.value = options
    if (!options.length) {
      selectedSubjectId.value = null
      tree.value = []
      return
    }
    if (selectedSubjectId.value === null || !options.some((item) => item.id === selectedSubjectId.value)) {
      selectedSubjectId.value = options[0].id
    }
  } catch (error) {
    subjectError.value = getErrorMessage(error, '加载科目选项失败，请稍后重试')
    subjects.value = []
    selectedSubjectId.value = null
  } finally {
    subjectLoading.value = false
  }
}

async function loadTree() {
  if (selectedSubjectId.value === null) {
    tree.value = []
    loadError.value = ''
    return
  }
  loading.value = true
  loadError.value = ''
  try {
    const result = await fetchKnowledgePointTree({
      subjectId: selectedSubjectId.value,
      grade: typeof filters.grade === 'number' ? filters.grade : undefined,
      status: typeof filters.status === 'number' ? filters.status : undefined,
      keyword: filters.keyword.trim() || undefined,
    })
    tree.value = result
    tableKey.value += 1
  } catch (error) {
    tree.value = []
    loadError.value = getErrorMessage(error, '加载知识点树失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

function handleSubjectChange() {
  // 切换科目后，若当前筛选年级超出新科目范围则清空
  if (typeof filters.grade === 'number' && selectedSubject.value) {
    if (filters.grade < selectedSubject.value.gradeMin || filters.grade > selectedSubject.value.gradeMax) {
      filters.grade = ''
    }
  }
  void loadTree()
}

function handleSearch() {
  void loadTree()
}

function handleReset() {
  filters.keyword = ''
  filters.grade = ''
  filters.status = ''
  void loadTree()
}

async function reloadAll() {
  await loadSubjects()
  if (selectedSubjectId.value !== null) {
    await loadTree()
  }
}

/* ============================ 新增 / 编辑表单 ============================ */

interface PointForm {
  subjectId: number | null
  parentId: number | null
  parentName: string
  pointCode: string
  pointName: string
  description: string
  gradeMin: number | null
  gradeMax: number | null
  difficulty: number
  sortOrder: number | null
  status: number
}

const dialog = reactive<{
  visible: boolean
  mode: 'create' | 'edit'
  pointId: number | null
}>({
  visible: false,
  mode: 'create',
  pointId: null,
})

const formRef = ref<FormInstance>()
const submitting = ref(false)
const submitError = ref('')

const form = reactive<PointForm>({
  subjectId: null,
  parentId: null,
  parentName: '',
  pointCode: '',
  pointName: '',
  description: '',
  gradeMin: null,
  gradeMax: null,
  difficulty: 2,
  sortOrder: null,
  status: 1,
})

const formSubject = computed(
  () => subjects.value.find((item) => item.id === form.subjectId) ?? selectedSubject.value,
)

const formGradeOptions = computed(() => {
  const subject = formSubject.value
  if (!subject) {
    return []
  }
  return GRADE_OPTIONS.filter(
    (grade) => grade.value >= subject.gradeMin && grade.value <= subject.gradeMax,
  )
})

function validateGradeMin(
  _rule: unknown,
  _value: number | null,
  callback: (error?: string | Error) => void,
) {
  const subject = formSubject.value
  if (form.gradeMin === null) {
    callback(new Error('请选择最低年级'))
    return
  }
  if (subject && (form.gradeMin < subject.gradeMin || form.gradeMin > subject.gradeMax)) {
    callback(new Error(`最低年级须在科目范围（${gradeLabel(subject.gradeMin)}至${gradeLabel(subject.gradeMax)}）内`))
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
  const subject = formSubject.value
  if (form.gradeMax === null) {
    callback(new Error('请选择最高年级'))
    return
  }
  if (subject && (form.gradeMax < subject.gradeMin || form.gradeMax > subject.gradeMax)) {
    callback(new Error(`最高年级须在科目范围（${gradeLabel(subject.gradeMin)}至${gradeLabel(subject.gradeMax)}）内`))
    return
  }
  if (form.gradeMin !== null && form.gradeMin > form.gradeMax) {
    callback(new Error('最低年级不能大于最高年级'))
    return
  }
  callback()
}

const rules: FormRules<PointForm> = {
  pointCode: [
    { required: true, whitespace: true, message: '请输入知识点编码', trigger: 'blur' },
    { max: 64, message: '知识点编码长度不能超过 64 个字符', trigger: ['blur', 'change'] },
    {
      pattern: /^[A-Za-z0-9_.-]+$/,
      message: '知识点编码只能包含字母、数字、下划线、短横线和点',
      trigger: ['blur', 'change'],
    },
  ],
  pointName: [
    { required: true, whitespace: true, message: '请输入知识点名称', trigger: 'blur' },
    { max: 128, message: '知识点名称长度不能超过 128 个字符', trigger: ['blur', 'change'] },
  ],
  gradeMin: [{ validator: validateGradeMin, trigger: 'change' }],
  gradeMax: [{ validator: validateGradeMax, trigger: 'change' }],
  description: [{ max: 500, message: '知识点描述长度不能超过 500 个字符', trigger: ['blur', 'change'] }],
}

function resetForm() {
  const subject = selectedSubject.value
  Object.assign(form, {
    subjectId: subject?.id ?? null,
    parentId: null,
    parentName: '',
    pointCode: '',
    pointName: '',
    description: '',
    gradeMin: subject?.gradeMin ?? null,
    gradeMax: subject?.gradeMax ?? null,
    difficulty: 2,
    sortOrder: null,
    status: 1,
  } satisfies PointForm)
}

function openCreateRoot() {
  if (!selectedSubject.value) {
    ElMessage.warning('请先选择科目')
    return
  }
  resetForm()
  dialog.mode = 'create'
  dialog.pointId = null
  submitError.value = ''
  dialog.visible = true
  void nextTick(() => formRef.value?.clearValidate())
}

function openCreateChild(row: KnowledgePointNode) {
  if (!selectedSubject.value) {
    return
  }
  resetForm()
  form.parentId = row.id
  form.parentName = row.pointName
  // 子节点默认沿用父节点年级范围（必然在科目范围内）
  form.gradeMin = row.gradeMin
  form.gradeMax = row.gradeMax
  dialog.mode = 'create'
  dialog.pointId = null
  submitError.value = ''
  dialog.visible = true
  void nextTick(() => formRef.value?.clearValidate())
}

function openEdit(row: KnowledgePointNode) {
  Object.assign(form, {
    subjectId: row.subjectId,
    parentId: row.parentId ?? null,
    parentName: '',
    pointCode: row.pointCode,
    pointName: row.pointName,
    description: row.description ?? '',
    gradeMin: row.gradeMin,
    gradeMax: row.gradeMax,
    difficulty: row.difficulty,
    sortOrder: row.sortOrder,
    status: row.status,
  } satisfies PointForm)
  dialog.mode = 'edit'
  dialog.pointId = row.id
  submitError.value = ''
  dialog.visible = true
  void nextTick(() => formRef.value?.clearValidate())
}

function resetDialogState() {
  resetForm()
  submitError.value = ''
}

function trimToNull(value: string): string | null {
  const trimmed = value.trim()
  return trimmed === '' ? null : trimmed
}

function normalizeSortOrder(value: number | null): number | null {
  if (value === null || value === undefined || Number.isNaN(value)) {
    return null
  }
  return value
}

async function handleSubmit() {
  if (!formRef.value || submitting.value) {
    return
  }
  submitError.value = ''
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid || form.gradeMin === null || form.gradeMax === null) {
    return
  }
  submitting.value = true
  const sortOrder = normalizeSortOrder(form.sortOrder)
  try {
    if (dialog.mode === 'create') {
      if (form.subjectId === null) {
        submitError.value = '请先选择科目'
        return
      }
      const payload: KnowledgePointCreatePayload = {
        subjectId: form.subjectId,
        parentId: form.parentId,
        pointCode: form.pointCode.trim(),
        pointName: form.pointName.trim(),
        description: trimToNull(form.description),
        gradeMin: form.gradeMin,
        gradeMax: form.gradeMax,
        difficulty: form.difficulty,
        sortOrder,
        status: form.status,
      }
      await createKnowledgePoint(payload)
      ElMessage.success(form.parentId === null ? '新增根知识点成功' : '新增子知识点成功')
    } else if (dialog.pointId !== null) {
      const payload: KnowledgePointUpdatePayload = {
        pointCode: form.pointCode.trim(),
        pointName: form.pointName.trim(),
        description: trimToNull(form.description),
        gradeMin: form.gradeMin,
        gradeMax: form.gradeMax,
        difficulty: form.difficulty,
        sortOrder,
        status: form.status,
      }
      await updateKnowledgePoint(dialog.pointId, payload)
      ElMessage.success('更新知识点成功')
    }
    dialog.visible = false
    await loadTree()
  } catch (error) {
    submitError.value = getErrorMessage(error, '保存失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

/* ============================ 移动 ============================ */

const moveDialog = reactive<{
  visible: boolean
  pointId: number | null
  pointName: string
  currentParentId: number | null
  targetParentId: number | null
  sortOrder: number | null
  optionsLoading: boolean
  treeOptions: KnowledgePointNode[]
}>({
  visible: false,
  pointId: null,
  pointName: '',
  currentParentId: null,
  targetParentId: null,
  sortOrder: null,
  optionsLoading: false,
  treeOptions: [],
})

const moving = ref(false)
const moveError = ref('')

function filterMoveOptions(nodes: KnowledgePointNode[], excludeId: number): KnowledgePointNode[] {
  const result: KnowledgePointNode[] = []
  for (const node of nodes) {
    if (node.id === excludeId) {
      continue
    }
    result.push({
      ...node,
      children: filterMoveOptions(node.children ?? [], excludeId),
    })
  }
  return result
}

async function openMove(row: KnowledgePointNode) {
  if (selectedSubjectId.value === null) {
    return
  }
  Object.assign(moveDialog, {
    visible: true,
    pointId: row.id,
    pointName: row.pointName,
    currentParentId: row.parentId ?? null,
    targetParentId: row.parentId ?? null,
    sortOrder: null,
    optionsLoading: true,
    treeOptions: [],
  })
  moveError.value = ''
  try {
    await nextTick()
    const fullTree = await fetchKnowledgePointTree({ subjectId: selectedSubjectId.value })
    moveDialog.treeOptions = filterMoveOptions(fullTree, row.id)
  } catch (error) {
    moveError.value = getErrorMessage(error, '加载可选父知识点失败')
  } finally {
    moveDialog.optionsLoading = false
  }
}

async function handleMove() {
  if (moving.value || moveDialog.pointId === null) {
    return
  }
  moveError.value = ''
  const targetParentId = moveDialog.targetParentId ?? null
  if (targetParentId === moveDialog.currentParentId && moveDialog.sortOrder === null) {
    moveError.value = '请选择新的父知识点，或填写新的排序值'
    return
  }
  moving.value = true
  try {
    await moveKnowledgePoint(moveDialog.pointId, {
      parentId: targetParentId,
      sortOrder: normalizeSortOrder(moveDialog.sortOrder),
    })
    ElMessage.success(
      targetParentId === null ? `已将「${moveDialog.pointName}」移动到根级` : '移动知识点成功',
    )
    moveDialog.visible = false
    await loadTree()
  } catch (error) {
    moveError.value = getErrorMessage(error, '移动失败，请稍后重试')
  } finally {
    moving.value = false
  }
}

/* ============================ 删除 ============================ */

async function handleDelete(row: KnowledgePointNode) {
  const hasChildren = (row.children?.length ?? 0) > 0
  try {
    await ElMessageBox.confirm(
      hasChildren
        ? `「${row.pointName}」下存在子知识点，需先删除全部子知识点后才能删除该节点。确定尝试删除吗？`
        : `确定删除知识点「${row.pointName}」（编码 ${row.pointCode}）吗？删除后不可恢复；若仍被题目引用将无法删除。`,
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
    await deleteKnowledgePoint(row.id)
    ElMessage.success('删除成功')
    await loadTree()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '删除失败，请稍后重试'))
  } finally {
    deletingId.value = null
  }
}

onMounted(async () => {
  await loadSubjects()
  if (selectedSubjectId.value !== null) {
    await loadTree()
  }
})
</script>

<template>
  <div class="knowledge-page">
    <!-- 科目与筛选 -->
    <section class="panel filter-panel">
      <div class="filter-bar">
        <div class="filter-fields">
          <el-select
            v-model="selectedSubjectId"
            class="subject-select"
            placeholder="请选择科目"
            filterable
            :loading="subjectLoading"
            :disabled="!subjects.length"
            aria-label="选择科目"
            data-testid="knowledge-subject-select"
            @change="handleSubjectChange"
          >
            <el-option
              v-for="subject in subjects"
              :key="subject.id"
              :label="`${subject.subjectName}（${subject.subjectCode}）`"
              :value="subject.id"
            >
              <div class="subject-option">
                <span>{{ subject.subjectName }}（{{ subject.subjectCode }}）</span>
                <small>{{ gradeRangeLabel(subject.gradeMin, subject.gradeMax) }}</small>
              </div>
            </el-option>
          </el-select>
          <el-select
            v-model="filters.grade"
            class="filter-select"
            placeholder="全部年级"
            clearable
            :disabled="!selectedSubject"
            aria-label="年级筛选"
            @change="handleSearch"
          >
            <el-option
              v-for="grade in subjectGradeOptions"
              :key="grade.value"
              :label="grade.label"
              :value="grade.value"
            />
          </el-select>
          <el-select
            v-model="filters.status"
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
          <el-input
            v-model="filters.keyword"
            class="filter-keyword"
            placeholder="知识点名称 / 编码 / 描述"
            :prefix-icon="Search"
            clearable
            maxlength="64"
            aria-label="知识点关键字"
            @keyup.enter="handleSearch"
            @clear="handleSearch"
          />
          <el-button
            type="primary"
            :icon="Search"
            :disabled="!selectedSubject"
            data-testid="knowledge-search-btn"
            @click="handleSearch"
          >
            查询
          </el-button>
          <el-button :icon="RefreshLeft" :disabled="!selectedSubject" @click="handleReset">
            重置
          </el-button>
        </div>
        <el-button
          type="primary"
          :icon="Plus"
          class="create-button"
          :disabled="!selectedSubject"
          data-testid="knowledge-create-root-btn"
          @click="openCreateRoot"
        >
          新增根知识点
        </el-button>
      </div>
    </section>

    <!-- 树形表格 -->
    <section class="panel table-panel">
      <header class="panel-head">
        <div>
          <h3>
            知识点树
            <template v-if="selectedSubject">
              <span class="subject-badge">
                {{ selectedSubject.subjectName }} · {{ gradeRangeLabel(selectedSubject.gradeMin, selectedSubject.gradeMax) }}
              </span>
            </template>
          </h3>
          <p>
            数据来自后端 /api/knowledge-points/tree（仅当前登录租户）· 支持多级树与按年级/状态/关键字筛选，筛选结果保留祖先链路
          </p>
        </div>
        <el-button
          :icon="Refresh"
          circle
          :loading="loading || subjectLoading"
          :disabled="!selectedSubject"
          aria-label="刷新知识点树"
          title="刷新"
          @click="loadTree"
        />
      </header>

      <!-- 科目加载失败 -->
      <div v-if="subjectError" class="state-block error-state" role="alert">
        <strong>科目选项加载失败</strong>
        <p>{{ subjectError }}</p>
        <el-button type="primary" :icon="Refresh" @click="reloadAll">重新加载</el-button>
      </div>

      <!-- 暂无启用科目 -->
      <div v-else-if="!subjectLoading && !subjects.length" class="state-block">
        <el-empty :image-size="96" description="暂无启用科目，请先到科目管理中创建并启用科目">
          <el-button type="primary" :icon="Plus" @click="router.push('/subjects')">
            前往科目管理
          </el-button>
        </el-empty>
      </div>

      <template v-else>
        <div v-if="loadError" class="state-block error-state" role="alert">
          <strong>知识点树加载失败</strong>
          <p>{{ loadError }}</p>
          <el-button type="primary" :icon="Refresh" @click="loadTree">重新加载</el-button>
        </div>

        <template v-else>
          <div class="table-scroll">
            <el-table
              :key="tableKey"
              v-loading="loading || subjectLoading"
              :data="tree"
              class="knowledge-table"
              row-key="id"
              :tree-props="{ children: 'children' }"
              default-expand-all
              element-loading-text="正在加载知识点树…"
            >
              <el-table-column label="知识点名称" min-width="260">
                <template #default="{ row }">
                  <div class="name-cell">
                    <div class="name-text">
                      <strong>{{ row.pointName }}</strong>
                      <small v-if="row.description" :title="row.description">{{ row.description }}</small>
                    </div>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="知识点编码" width="170">
                <template #default="{ row }">
                  <span class="point-code">{{ row.pointCode }}</span>
                </template>
              </el-table-column>
              <el-table-column label="适用年级" width="150">
                <template #default="{ row }">
                  <span class="grade-text">{{ gradeRangeLabel(row.gradeMin, row.gradeMax) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="难度" width="96">
                <template #default="{ row }">
                  <el-tag :type="difficultyTagType(row.difficulty)" effect="plain" round size="small">
                    {{ difficultyLabel(row.difficulty) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="排序" width="78" align="center">
                <template #default="{ row }">
                  <span class="sort-text">{{ row.sortOrder }}</span>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="86">
                <template #default="{ row }">
                  <span :class="row.status === 1 ? 'status-on' : 'status-off'">
                    {{ row.status === 1 ? '启用' : '停用' }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="更新时间" width="146">
                <template #default="{ row }">{{ formatDateTime(row.updatedAt) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="300" fixed="right">
                <template #default="{ row }">
                  <div class="row-actions">
                    <el-button
                      link
                      type="primary"
                      :icon="FolderAdd"
                      data-testid="knowledge-create-child-btn"
                      @click="openCreateChild(row)"
                    >
                      新增子级
                    </el-button>
                    <el-button
                      link
                      type="primary"
                      :icon="EditPen"
                      data-testid="knowledge-edit-btn"
                      @click="openEdit(row)"
                    >
                      编辑
                    </el-button>
                    <el-button
                      link
                      type="primary"
                      :icon="ArrowRight"
                      data-testid="knowledge-move-btn"
                      @click="openMove(row)"
                    >
                      移动
                    </el-button>
                    <el-button
                      link
                      type="danger"
                      :icon="Delete"
                      :loading="deletingId === row.id"
                      data-testid="knowledge-delete-btn"
                      @click="handleDelete(row)"
                    >
                      删除
                    </el-button>
                  </div>
                </template>
              </el-table-column>

              <template #empty>
                <div class="empty-state">
                  <el-empty
                    :image-size="92"
                    :description="
                      loading
                        ? '正在加载知识点树…'
                        : hasActiveFilters
                          ? '未找到符合条件的知识点'
                          : '当前科目暂无知识点，先创建第一个根知识点吧'
                    "
                  >
                    <el-button v-if="!loading && hasActiveFilters" @click="handleReset">
                      清空筛选条件
                    </el-button>
                    <el-button
                      v-else-if="!loading"
                      type="primary"
                      :icon="Plus"
                      data-testid="knowledge-empty-create-btn"
                      @click="openCreateRoot"
                    >
                      新增根知识点
                    </el-button>
                  </el-empty>
                </div>
              </template>
            </el-table>
          </div>

          <footer class="table-footnote">
            <span>共 {{ tree.length }} 个根节点 · 子节点已按排序值升序展示</span>
            <span>拖动排序为后续增强功能，当前可通过「编辑 / 移动」调整排序值与父级</span>
          </footer>
        </template>
      </template>
    </section>

    <!-- 新增 / 编辑弹窗 -->
    <el-dialog
      v-model="dialog.visible"
      :title="dialog.mode === 'create' ? (form.parentId === null ? '新增根知识点' : '新增子知识点') : '编辑知识点'"
      width="min(680px, 94vw)"
      top="6vh"
      append-to-body
      :close-on-click-modal="false"
      :close-on-press-escape="!submitting"
      :show-close="!submitting"
      class="knowledge-dialog"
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

      <div class="dialog-context">
        <div>
          <span class="context-label">所属科目</span>
          <strong>{{ formSubject?.subjectName ?? '—' }}</strong>
          <small v-if="formSubject">
            （{{ gradeRangeLabel(formSubject.gradeMin, formSubject.gradeMax) }}）
          </small>
        </div>
        <div v-if="dialog.mode === 'create'">
          <span class="context-label">父级知识点</span>
          <strong>{{ form.parentId === null ? '根级（无父节点）' : form.parentName }}</strong>
        </div>
        <div v-else>
          <span class="context-label">父级知识点</span>
          <strong>{{ form.parentId === null ? '根级（无父节点）' : `ID ${form.parentId}` }}</strong>
          <small>（编辑时不可更换父级，请使用「移动」）</small>
        </div>
      </div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="knowledge-form"
        @submit.prevent
      >
        <div class="form-grid">
          <el-form-item label="知识点编码" prop="pointCode">
            <el-input v-model="form.pointCode" placeholder="如 MATH-7-01" maxlength="64" />
          </el-form-item>
          <el-form-item label="知识点名称" prop="pointName">
            <el-input v-model="form.pointName" placeholder="如 有理数" maxlength="128" />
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
          <el-form-item label="难度" prop="difficulty">
            <el-select v-model="form.difficulty" class="full-width">
              <el-option
                v-for="option in DIFFICULTY_OPTIONS"
                :key="option.value"
                :label="`${option.label}（${option.value}）`"
                :value="option.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="状态" prop="status">
            <el-radio-group v-model="form.status">
              <el-radio-button :value="1">启用</el-radio-button>
              <el-radio-button :value="0">停用</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="排序值" prop="sortOrder" class="form-item-full">
            <el-input-number
              v-model="form.sortOrder"
              :min="0"
              :max="999999"
              :step="10"
              controls-position="right"
              placeholder="留空自动追加到同级末尾（步长 10）"
              class="sort-input"
            />
            <p class="field-hint">
              数值越小越靠前；留空时：新增自动追加到同级末尾，编辑保持原排序值不变，移动追加到目标同级末尾。
            </p>
          </el-form-item>
          <el-form-item label="知识点描述" prop="description" class="form-item-full">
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
      </el-form>

      <template #footer>
        <div class="dialog-footer">
          <el-button :disabled="submitting" @click="dialog.visible = false">取消</el-button>
          <el-button
            type="primary"
            :loading="submitting"
            data-testid="knowledge-submit-btn"
            @click="handleSubmit"
          >
            {{ dialog.mode === 'create' ? '确认新增' : '保存修改' }}
          </el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 移动弹窗 -->
    <el-dialog
      v-model="moveDialog.visible"
      title="移动知识点"
      width="min(560px, 94vw)"
      append-to-body
      :close-on-click-modal="false"
      :close-on-press-escape="!moving"
      :show-close="!moving"
      class="knowledge-dialog"
      @closed="moveError = ''"
    >
      <el-alert
        v-if="moveError"
        :title="moveError"
        type="error"
        show-icon
        :closable="false"
        class="submit-alert"
      />
      <p class="move-target">
        移动「<strong>{{ moveDialog.pointName }}</strong>」到新的父级；选择框清空表示移动到根级。
      </p>
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="目标父知识点">
          <el-tree-select
            v-model="moveDialog.targetParentId"
            :data="moveDialog.treeOptions"
            :props="{ label: 'pointName', children: 'children' }"
            node-key="id"
            check-strictly
            default-expand-all
            filterable
            clearable
            :loading="moveDialog.optionsLoading"
            placeholder="留空表示移动到根级"
            class="full-width"
            data-testid="knowledge-move-parent-select"
          />
          <p class="field-hint">
            不可选择当前知识点本身及其子孙节点（后端会再次校验循环父子关系）；仅可选择同一科目下的知识点。
          </p>
        </el-form-item>
        <el-form-item label="新的排序值（选填）">
          <el-input-number
            v-model="moveDialog.sortOrder"
            :min="0"
            :max="999999"
            :step="10"
            controls-position="right"
            placeholder="留空自动追加到目标同级末尾"
            class="sort-input"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button :disabled="moving" @click="moveDialog.visible = false">取消</el-button>
          <el-button
            type="primary"
            :loading="moving"
            data-testid="knowledge-move-submit-btn"
            @click="handleMove"
          >
            确认移动
          </el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.knowledge-page {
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

.subject-select {
  width: 220px;
}

.filter-select {
  width: 128px;
}

.filter-status {
  width: 114px;
}

.filter-keyword {
  width: 230px;
}

.create-button {
  flex-shrink: 0;
}

.subject-option {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
}

.subject-option small {
  color: var(--ink-400);
  font-size: 11.5px;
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
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin: 0;
  color: var(--ink-900);
  font-size: 16px;
  font-weight: 700;
}

.subject-badge {
  padding: 2px 9px;
  color: var(--brand-600);
  font-size: 11.5px;
  font-weight: 600;
  background: var(--brand-50);
  border-radius: 999px;
}

.panel-head p {
  margin: 4px 0 0;
  color: var(--ink-400);
  font-size: 12px;
  line-height: 1.6;
}

.table-scroll {
  width: 100%;
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
  border: 1px solid #eef2f7;
  border-radius: 14px;
}

.knowledge-table {
  min-width: 1180px;
  --el-table-border-color: #eef2f7;
  --el-table-header-bg-color: #f8f9fc;
  --el-table-header-text-color: #64748b;
  --el-table-row-hover-bg-color: #fafbff;
  --el-table-bg-color: transparent;
  --el-table-tr-bg-color: transparent;
}

.knowledge-table :deep(th.el-table__cell) {
  font-size: 12px;
  font-weight: 600;
}

.knowledge-table :deep(td.el-table__cell) {
  color: var(--ink-700);
  font-size: 13px;
}

.knowledge-table :deep(.el-table__empty-block) {
  min-height: 240px;
}

.knowledge-table :deep(.el-table__indent) {
  padding-left: 4px !important;
}

.knowledge-table :deep(.el-table__expand-icon) {
  color: var(--brand-600);
}

.name-cell {
  display: flex;
  gap: 10px;
  align-items: center;
  min-width: 0;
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
  max-width: 320px;
  color: var(--ink-400);
  font-size: 11.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.point-code {
  color: var(--ink-700);
  font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', monospace;
  font-size: 12.5px;
  font-weight: 600;
}

.grade-text {
  font-size: 12.5px;
}

.sort-text {
  display: inline-block;
  min-width: 34px;
  padding: 2px 7px;
  color: var(--ink-700);
  font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', monospace;
  font-size: 12px;
  background: #f4f6fb;
  border-radius: 7px;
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

.row-actions {
  display: flex;
  align-items: center;
  white-space: nowrap;
}

.row-actions :deep(.el-button + .el-button) {
  margin-left: 8px;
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

.table-footnote {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: space-between;
  padding-top: 14px;
  color: var(--ink-400);
  font-size: 12px;
}

/* ============ 弹窗表单 ============ */
.submit-alert {
  margin-bottom: 16px;
  border-radius: 10px;
}

.dialog-context {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 24px;
  padding: 10px 14px;
  margin-bottom: 16px;
  font-size: 12.5px;
  line-height: 1.6;
  background: #f8f9fc;
  border: 1px solid #eef2f7;
  border-radius: 12px;
}

.context-label {
  margin-right: 6px;
  color: var(--ink-400);
}

.dialog-context strong {
  color: var(--ink-900);
  font-weight: 600;
}

.dialog-context small {
  color: var(--ink-400);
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

.knowledge-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.knowledge-form :deep(.el-form-item__label) {
  padding-bottom: 6px;
  color: var(--ink-700);
  font-size: 13px;
  font-weight: 600;
  line-height: 1.2;
}

.knowledge-form :deep(.el-select__wrapper),
.knowledge-form :deep(.el-input__wrapper) {
  border-radius: 10px;
}

.sort-input {
  width: 260px;
}

.field-hint {
  width: 100%;
  margin: 6px 0 0;
  color: var(--ink-400);
  font-size: 12px;
  line-height: 1.55;
}

.move-target {
  margin: 0 0 16px;
  color: var(--ink-700);
  font-size: 13px;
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

:global(.knowledge-dialog) {
  border-radius: 18px;
}

:global(.knowledge-dialog .el-dialog__header) {
  padding: 20px 22px 8px;
}

:global(.knowledge-dialog .el-dialog__title) {
  color: var(--ink-900);
  font-size: 17px;
  font-weight: 700;
}

:global(.knowledge-dialog .el-dialog__body) {
  max-height: 68vh;
  padding: 10px 22px 4px;
  overflow-y: auto;
}

:global(.knowledge-dialog .el-dialog__footer) {
  padding: 12px 22px 20px;
}

/* ============ 响应式 ============ */
@media (max-width: 900px) {
  .filter-bar {
    flex-direction: column;
    align-items: stretch;
  }

  .filter-fields {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .subject-select,
  .filter-keyword {
    grid-column: 1 / -1;
    width: 100%;
  }

  .filter-select,
  .filter-status {
    width: 100%;
  }

  .create-button {
    width: 100%;
  }
}

@media (max-width: 760px) {
  .panel {
    padding: 16px;
  }

  .filter-panel {
    padding: 14px;
  }

  .form-grid {
    grid-template-columns: 1fr;
  }

  .sort-input {
    width: 100%;
  }
}
</style>
