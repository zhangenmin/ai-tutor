<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormItemRule } from 'element-plus'
import {
  ArrowLeft,
  CircleCheck,
  Clock,
  Delete,
  EditPen,
  InfoFilled,
  Plus,
  Promotion,
  Refresh,
  RefreshLeft,
  Search,
  Tickets,
  View,
  Warning,
} from '@element-plus/icons-vue'
import { fetchSubjectOptions } from '@/api/subjects'
import {
  closeHomework,
  createHomework,
  deleteHomework,
  fetchHomework,
  fetchHomeworkQuestionOptions,
  fetchHomeworkSubmission,
  fetchHomeworkSubmissions,
  fetchHomeworks,
  gradeHomeworkSubmission,
  publishHomework,
  updateHomework,
} from '@/api/homeworks'
import type {
  HomeworkCreatePayload,
  HomeworkDetail,
  HomeworkListItem,
  HomeworkQuestionDetail,
  HomeworkQuestionOption,
  HomeworkStatus,
  HomeworkSubmissionDetail,
  HomeworkSubmissionListItem,
  HomeworkUpdatePayload,
  Subject,
  SubmissionStatus,
} from '@/types/api'
import { getErrorMessage } from '@/utils/error'
import {
  QUESTION_TYPE_OPTIONS,
  formatAnswerContent,
  isChoiceType,
  questionTypeLabel,
} from '@/utils/question'
import {
  HOMEWORK_STATUS_OPTIONS,
  SUBMISSION_STATUS_OPTIONS,
  formatDateTime,
  formatDueAt,
  formatStudentAnswer,
  homeworkStatusLabel,
  homeworkStatusTagType,
  submissionStatusLabel,
  submissionStatusTagType,
} from '@/utils/homework'

const router = useRouter()
const PAGE_SIZES = [10, 20, 50, 100]
const DEFAULT_QUESTION_SCORE = 10

interface FormQuestionItem {
  questionId: number
  score: number
}

/* ============================ 科目与筛选 ============================ */

const subjects = ref<Subject[]>([])
const subjectLoading = ref(false)
const subjectError = ref('')

const filters = reactive<{
  keyword: string
  subjectId: number | null
  status: HomeworkStatus | ''
}>({
  keyword: '',
  subjectId: null,
  status: '',
})

const pagination = reactive({
  page: 1,
  size: 10,
  total: 0,
})

const rows = ref<HomeworkListItem[]>([])
const loading = ref(false)
const loadError = ref('')

const hasActiveFilters = computed(
  () => filters.keyword.trim() !== '' || filters.subjectId !== null || filters.status !== '',
)

async function loadSubjects() {
  subjectLoading.value = true
  subjectError.value = ''
  try {
    subjects.value = await fetchSubjectOptions()
  } catch (error) {
    subjects.value = []
    subjectError.value = getErrorMessage(error, '加载科目选项失败，请稍后重试')
  } finally {
    subjectLoading.value = false
  }
}

async function loadHomeworks() {
  loading.value = true
  loadError.value = ''
  try {
    const result = await fetchHomeworks({
      page: pagination.page,
      size: pagination.size,
      keyword: filters.keyword.trim() || undefined,
      subjectId: typeof filters.subjectId === 'number' ? filters.subjectId : undefined,
      status: filters.status || undefined,
    })
    rows.value = result.records
    pagination.total = result.total
    if (!result.records.length && result.total > 0 && pagination.page > 1) {
      pagination.page = Math.max(1, Math.ceil(result.total / pagination.size))
      loading.value = false
      await loadHomeworks()
    }
  } catch (error) {
    rows.value = []
    pagination.total = 0
    loadError.value = getErrorMessage(error, '作业列表加载失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pagination.page = 1
  void loadHomeworks()
}

function handleReset() {
  filters.keyword = ''
  filters.subjectId = null
  filters.status = ''
  pagination.page = 1
  void loadHomeworks()
}

function handlePageChange(page: number) {
  pagination.page = page
  void loadHomeworks()
}

function handleSizeChange(size: number) {
  pagination.size = size
  pagination.page = 1
  void loadHomeworks()
}

async function reloadAll() {
  await loadSubjects()
  await loadHomeworks()
}

/* ============================ 新建 / 编辑表单 ============================ */

const formRef = ref<FormInstance>()
const formDialog = reactive<{
  visible: boolean
  editId: number | null
}>({
  visible: false,
  editId: null,
})

const editingDetail = ref<HomeworkDetail | null>(null)
const form = reactive<{
  subjectId: number | null
  homeworkCode: string
  title: string
  description: string
  dueAt: Date | null
  items: FormQuestionItem[]
}>({
  subjectId: null,
  homeworkCode: '',
  title: '',
  description: '',
  dueAt: null,
  items: [],
})

const questionOptions = ref<HomeworkQuestionOption[]>([])
const questionOptionsLoading = ref(false)
const questionOptionsError = ref('')
const questionToAdd = ref<number | null>(null)
const submitting = ref(false)
const submitError = ref('')

const isEditMode = computed(() => formDialog.editId !== null)
const selectedQuestionIds = computed(() => new Set(form.items.map((item) => item.questionId)))
const availableQuestionOptions = computed(() =>
  questionOptions.value.filter((option) => !selectedQuestionIds.value.has(option.id)),
)

const validateItems: FormItemRule['validator'] = (_rule, value, callback) => {
  const items = (value ?? []) as FormQuestionItem[]
  if (!items.length) {
    callback(new Error('请至少添加一道题目'))
    return
  }
  for (const item of items) {
    if (
      typeof item.score !== 'number' ||
      !Number.isInteger(item.score) ||
      item.score < 1 ||
      item.score > 100
    ) {
      callback(new Error('每题分值必须为 1-100 的整数'))
      return
    }
  }
  callback()
}

const formRules: Record<string, FormItemRule[]> = {
  subjectId: [{ required: true, message: '请选择所属科目', trigger: 'change' }],
  homeworkCode: [
    { required: true, message: '请输入作业编码', trigger: 'blur' },
    { max: 64, message: '作业编码长度不能超过 64 个字符', trigger: 'blur' },
    {
      pattern: /^[A-Za-z0-9_.-]+$/,
      message: '作业编码只能包含字母、数字、下划线、短横线和点',
      trigger: 'blur',
    },
  ],
  title: [
    { required: true, message: '请输入作业标题', trigger: 'blur' },
    { max: 200, message: '作业标题长度不能超过 200 个字符', trigger: 'blur' },
  ],
  description: [{ max: 5000, message: '作业说明长度不能超过 5000 个字符', trigger: 'blur' }],
  items: [{ validator: validateItems, trigger: 'change' }],
}

function defaultDueAt(): Date {
  return new Date(Date.now() + 7 * 24 * 60 * 60 * 1000)
}

function resetForm() {
  form.subjectId = null
  form.homeworkCode = ''
  form.title = ''
  form.description = ''
  form.dueAt = defaultDueAt()
  form.items = []
  questionToAdd.value = null
  questionOptions.value = []
  questionOptionsError.value = ''
  editingDetail.value = null
  submitError.value = ''
}

async function loadQuestionOptions(subjectId: number) {
  questionOptionsLoading.value = true
  questionOptionsError.value = ''
  try {
    questionOptions.value = await fetchHomeworkQuestionOptions(subjectId)
  } catch (error) {
    questionOptions.value = []
    questionOptionsError.value = getErrorMessage(error, '可选题目加载失败，请稍后重试')
  } finally {
    questionOptionsLoading.value = false
  }
}

function openCreate() {
  if (!subjects.value.length) {
    ElMessage.warning('暂无启用科目，请先在科目管理中创建并启用科目')
    return
  }
  resetForm()
  formDialog.editId = null
  formDialog.visible = true
  void nextTick(() => formRef.value?.clearValidate())
}

async function openEdit(row: HomeworkListItem) {
  if (row.status !== 'DRAFT') {
    ElMessage.warning('只有草稿作业可以编辑')
    return
  }
  submitError.value = ''
  formDialog.editId = row.id
  formDialog.visible = true
  try {
    const detail = await fetchHomework(row.id)
    if (detail.status !== 'DRAFT') {
      formDialog.visible = false
      ElMessage.warning('作业状态已变化，只有草稿作业可以编辑')
      await loadHomeworks()
      return
    }
    editingDetail.value = detail
    form.subjectId = detail.subjectId
    form.homeworkCode = detail.homeworkCode
    form.title = detail.title
    form.description = detail.description ?? ''
    form.dueAt = detail.dueAt ? new Date(detail.dueAt) : null
    form.items = detail.questions.map((question) => ({
      questionId: question.questionId,
      score: question.score,
    }))
    questionToAdd.value = null
    await loadQuestionOptions(detail.subjectId)
    await nextTick()
    formRef.value?.clearValidate()
  } catch (error) {
    formDialog.visible = false
    ElMessage.error(getErrorMessage(error, '作业详情加载失败，请稍后重试'))
  }
}

function handleFormSubjectChange(subjectId: number | null) {
  form.items = []
  questionToAdd.value = null
  if (typeof subjectId === 'number') {
    void loadQuestionOptions(subjectId)
  } else {
    questionOptions.value = []
  }
  void nextTick(() => formRef.value?.validateField('items').catch(() => undefined))
}

function questionMeta(questionId: number): HomeworkQuestionOption | HomeworkQuestionDetail | null {
  return (
    questionOptions.value.find((option) => option.id === questionId) ??
    editingDetail.value?.questions.find((question) => question.questionId === questionId) ??
    null
  )
}

function questionVersionLabel(questionId: number): string {
  const meta = questionMeta(questionId)
  if (meta && 'versionNo' in meta) {
    return `发布版本 v${meta.versionNo}`
  }
  return '已绑定版本'
}

function addQuestion() {
  if (typeof questionToAdd.value !== 'number') {
    ElMessage.warning('请先选择要添加的题目')
    return
  }
  if (selectedQuestionIds.value.has(questionToAdd.value)) {
    ElMessage.warning('该题目已添加')
    return
  }
  form.items.push({ questionId: questionToAdd.value, score: DEFAULT_QUESTION_SCORE })
  questionToAdd.value = null
  void nextTick(() => formRef.value?.validateField('items').catch(() => undefined))
}

function removeQuestion(index: number) {
  form.items.splice(index, 1)
  void nextTick(() => formRef.value?.validateField('items').catch(() => undefined))
}

function moveQuestion(index: number, offset: number) {
  const target = index + offset
  if (target < 0 || target >= form.items.length) {
    return
  }
  const [item] = form.items.splice(index, 1)
  form.items.splice(target, 0, item)
}

async function submitForm() {
  if (!formRef.value) {
    return
  }
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  if (typeof form.subjectId !== 'number') {
    return
  }
  const dueAt = form.dueAt ? new Date(form.dueAt).toISOString() : null
  const questions = form.items.map((item) => ({
    questionId: item.questionId,
    score: Number(item.score),
  }))
  const description = form.description.trim() || null

  submitting.value = true
  submitError.value = ''
  try {
    if (isEditMode.value && formDialog.editId !== null) {
      const payload: HomeworkUpdatePayload = {
        title: form.title.trim(),
        description,
        dueAt,
        questions,
      }
      await updateHomework(formDialog.editId, payload)
      ElMessage.success('作业草稿已更新')
    } else {
      const payload: HomeworkCreatePayload = {
        subjectId: form.subjectId,
        homeworkCode: form.homeworkCode.trim(),
        title: form.title.trim(),
        description,
        dueAt,
        questions,
      }
      await createHomework(payload)
      ElMessage.success('作业草稿已创建')
    }
    formDialog.visible = false
    await loadHomeworks()
  } catch (error) {
    submitError.value = getErrorMessage(error, '保存失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

/* ============================ 详情 / 发布 / 关闭 / 删除 ============================ */

const detailDialog = reactive<{
  visible: boolean
  loading: boolean
  error: string
  detail: HomeworkDetail | null
}>({
  visible: false,
  loading: false,
  error: '',
  detail: null,
})

async function loadDetail(id: number) {
  detailDialog.loading = true
  detailDialog.error = ''
  try {
    detailDialog.detail = await fetchHomework(id)
  } catch (error) {
    detailDialog.detail = null
    detailDialog.error = getErrorMessage(error, '作业详情加载失败，请稍后重试')
  } finally {
    detailDialog.loading = false
  }
}

async function openDetail(row: HomeworkListItem) {
  detailDialog.visible = true
  detailDialog.detail = null
  await loadDetail(row.id)
}

const busyId = ref<number | null>(null)

async function handlePublish(row: HomeworkListItem) {
  try {
    await ElMessageBox.confirm(
      `发布后将锁定当前题目版本与分值，并为当前租户全部在读学生生成待提交记录。确认发布作业「${row.title}」吗？`,
      '发布作业',
      {
        confirmButtonText: '确认发布',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
  } catch {
    return
  }
  busyId.value = row.id
  try {
    await publishHomework(row.id)
    ElMessage.success('作业已发布，已为学生生成待提交记录')
    await loadHomeworks()
    if (detailDialog.visible && detailDialog.detail?.id === row.id) {
      await loadDetail(row.id)
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '发布失败，请稍后重试'))
  } finally {
    busyId.value = null
  }
}

async function handleClose(row: HomeworkListItem) {
  try {
    await ElMessageBox.confirm(
      `关闭后学生将无法继续提交作业，教师仍可批改已提交的作业。确认关闭作业「${row.title}」吗？`,
      '关闭作业',
      {
        confirmButtonText: '确认关闭',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
  } catch {
    return
  }
  busyId.value = row.id
  try {
    await closeHomework(row.id)
    ElMessage.success('作业已关闭')
    await loadHomeworks()
    if (detailDialog.visible && detailDialog.detail?.id === row.id) {
      await loadDetail(row.id)
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '关闭失败，请稍后重试'))
  } finally {
    busyId.value = null
  }
}

async function handleDelete(row: HomeworkListItem) {
  try {
    await ElMessageBox.confirm(
      `删除后不可恢复，同时解除题目引用保护。确认删除草稿作业「${row.title}」吗？`,
      '删除作业草稿',
      {
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        type: 'warning',
        confirmButtonClass: 'el-button--danger',
      },
    )
  } catch {
    return
  }
  busyId.value = row.id
  try {
    await deleteHomework(row.id)
    ElMessage.success('作业草稿已删除')
    if (detailDialog.visible && detailDialog.detail?.id === row.id) {
      detailDialog.visible = false
    }
    await loadHomeworks()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '删除失败，请稍后重试'))
  } finally {
    busyId.value = null
  }
}

function answerScoringPoints(question: HomeworkQuestionDetail | HomeworkSubmissionDetail['answers'][number]) {
  const raw = question.answer?.answerData?.scoringPoints
  return Array.isArray(raw) ? raw.filter((item): item is string => typeof item === 'string') : []
}

function formatQuestionOptions(question: { options: Array<{ optionKey: string; optionContent: string }> }) {
  return question.options.map((option) => `${option.optionKey}. ${option.optionContent}`).join('　')
}

/* ============================ 提交列表与人工批改 ============================ */

const submissionsVisible = ref(false)
const activeHomework = ref<HomeworkListItem | null>(null)
const submissionFilters = reactive<{
  status: SubmissionStatus | ''
  studentKeyword: string
}>({
  status: '',
  studentKeyword: '',
})
const submissionPagination = reactive({
  page: 1,
  size: 10,
  total: 0,
})
const submissionRows = ref<HomeworkSubmissionListItem[]>([])
const submissionsLoading = ref(false)
const submissionsError = ref('')

const gradingActive = ref(false)
const gradingLoading = ref(false)
const gradingError = ref('')
const gradingDetail = ref<HomeworkSubmissionDetail | null>(null)
const gradingSubmitting = ref(false)
const gradeForm = reactive<{
  teacherComment: string
  answers: Array<{
    questionId: number
    score: number | undefined
    comment: string
  }>
}>({
  teacherComment: '',
  answers: [],
})

const gradingEditable = computed(() => gradingDetail.value?.status === 'PENDING_GRADE')

async function loadSubmissions() {
  if (!activeHomework.value) {
    return
  }
  submissionsLoading.value = true
  submissionsError.value = ''
  try {
    const result = await fetchHomeworkSubmissions(activeHomework.value.id, {
      page: submissionPagination.page,
      size: submissionPagination.size,
      status: submissionFilters.status || undefined,
      studentKeyword: submissionFilters.studentKeyword.trim() || undefined,
    })
    submissionRows.value = result.records
    submissionPagination.total = result.total
    if (!result.records.length && result.total > 0 && submissionPagination.page > 1) {
      submissionPagination.page = Math.max(1, Math.ceil(result.total / submissionPagination.size))
      submissionsLoading.value = false
      await loadSubmissions()
    }
  } catch (error) {
    submissionRows.value = []
    submissionPagination.total = 0
    submissionsError.value = getErrorMessage(error, '提交列表加载失败，请稍后重试')
  } finally {
    submissionsLoading.value = false
  }
}

function resetGradingState() {
  gradingActive.value = false
  gradingLoading.value = false
  gradingError.value = ''
  gradingDetail.value = null
  gradingSubmitting.value = false
  gradeForm.teacherComment = ''
  gradeForm.answers = []
}

async function openSubmissions(row: HomeworkListItem) {
  activeHomework.value = row
  submissionsVisible.value = true
  gradingActive.value = false
  resetGradingState()
  submissionFilters.status = ''
  submissionFilters.studentKeyword = ''
  submissionPagination.page = 1
  submissionPagination.total = 0
  submissionRows.value = []
  await loadSubmissions()
}

function handleSubmissionSearch() {
  submissionPagination.page = 1
  void loadSubmissions()
}

function handleSubmissionReset() {
  submissionFilters.status = ''
  submissionFilters.studentKeyword = ''
  submissionPagination.page = 1
  void loadSubmissions()
}

function handleSubmissionPageChange(page: number) {
  submissionPagination.page = page
  void loadSubmissions()
}

function handleSubmissionSizeChange(size: number) {
  submissionPagination.size = size
  submissionPagination.page = 1
  void loadSubmissions()
}

async function openGrading(row: HomeworkSubmissionListItem) {
  if (!activeHomework.value) {
    return
  }
  gradingActive.value = true
  gradingLoading.value = true
  gradingError.value = ''
  gradingDetail.value = null
  gradeForm.teacherComment = ''
  gradeForm.answers = []
  try {
    const detail = await fetchHomeworkSubmission(activeHomework.value.id, row.id)
    gradingDetail.value = detail
    gradeForm.teacherComment = detail.teacherComment ?? ''
    gradeForm.answers = detail.answers.map((answer) => ({
      questionId: answer.questionId,
      score: typeof answer.score === 'number' ? answer.score : undefined,
      comment: answer.comment ?? '',
    }))
  } catch (error) {
    gradingError.value = getErrorMessage(error, '提交详情加载失败，请稍后重试')
  } finally {
    gradingLoading.value = false
  }
}

function backToSubmissions() {
  resetGradingState()
  void loadSubmissions()
}

function validateGradeForm(): string | null {
  const detail = gradingDetail.value
  if (!detail) {
    return '提交详情尚未加载'
  }
  if (gradeForm.teacherComment.length > 2000) {
    return '教师总评长度不能超过 2000 个字符'
  }
  for (let index = 0; index < detail.answers.length; index += 1) {
    const answer = detail.answers[index]
    const formAnswer = gradeForm.answers[index]
    if (!formAnswer || typeof formAnswer.score !== 'number') {
      return `请为第 ${index + 1} 题填写得分`
    }
    if (
      !Number.isInteger(formAnswer.score) ||
      formAnswer.score < 0 ||
      formAnswer.score > answer.maxScore
    ) {
      return `第 ${index + 1} 题得分必须为 0-${answer.maxScore} 的整数`
    }
    if (formAnswer.comment.length > 1000) {
      return `第 ${index + 1} 题批注长度不能超过 1000 个字符`
    }
  }
  return null
}

async function submitGrade() {
  const detail = gradingDetail.value
  const homework = activeHomework.value
  if (!detail || !homework) {
    return
  }
  const validationError = validateGradeForm()
  if (validationError) {
    ElMessage.warning(validationError)
    return
  }
  gradingSubmitting.value = true
  gradingError.value = ''
  try {
    const updated = await gradeHomeworkSubmission(homework.id, detail.id, {
      teacherComment: gradeForm.teacherComment.trim() || null,
      answers: gradeForm.answers.map((answer) => ({
        questionId: answer.questionId,
        score: Number(answer.score),
        comment: answer.comment.trim() || null,
      })),
    })
    gradingDetail.value = updated
    gradeForm.teacherComment = updated.teacherComment ?? ''
    gradeForm.answers = updated.answers.map((answer) => ({
      questionId: answer.questionId,
      score: typeof answer.score === 'number' ? answer.score : undefined,
      comment: answer.comment ?? '',
    }))
    ElMessage.success('批改完成，结果已反馈给学生')
    await Promise.all([loadSubmissions(), loadHomeworks()])
  } catch (error) {
    gradingError.value = getErrorMessage(error, '批改失败，请稍后重试')
  } finally {
    gradingSubmitting.value = false
  }
}

function handleSubmissionsClosed() {
  resetGradingState()
  activeHomework.value = null
  submissionRows.value = []
  submissionPagination.total = 0
}

onMounted(async () => {
  await loadSubjects()
  await loadHomeworks()
})
</script>

<template>
  <div class="homework-page" data-testid="homework-page">
    <!-- 顶部阶段提示 -->
    <section class="ai-hint" data-testid="homework-ai-hint">
      <el-icon class="ai-hint-icon"><InfoFilled /></el-icon>
      <div class="ai-hint-text">
        <strong>作业管理与人工批改</strong>
        <span>
          当前支持作业布置、发布/关闭、学生提交进度跟踪与教师逐题人工评分；AI 辅助批改、图片上传与错题自动归档将在第三阶段接入
          <code>ai-tutor-ai</code>，本期不提供自动判分。
        </span>
      </div>
    </section>

    <!-- 筛选区 -->
    <section class="panel filter-panel">
      <div class="filter-bar">
        <div class="filter-fields">
          <el-input
            v-model="filters.keyword"
            class="filter-keyword"
            placeholder="作业编码 / 标题关键字"
            :prefix-icon="Search"
            clearable
            maxlength="128"
            aria-label="作业关键字"
            data-testid="homework-keyword-input"
            @keyup.enter="handleSearch"
            @clear="handleSearch"
          />
          <el-select
            v-model="filters.subjectId"
            class="filter-subject"
            placeholder="全部科目"
            clearable
            filterable
            :value-on-clear="null"
            :loading="subjectLoading"
            :disabled="!subjects.length"
            aria-label="科目筛选"
            data-testid="homework-subject-filter"
            @change="handleSearch"
          >
            <el-option
              v-for="subject in subjects"
              :key="subject.id"
              :label="`${subject.subjectName}（${subject.subjectCode}）`"
              :value="subject.id"
            />
          </el-select>
          <el-select
            v-model="filters.status"
            class="filter-select"
            placeholder="全部状态"
            clearable
            value-on-clear=""
            aria-label="作业状态筛选"
            data-testid="homework-status-filter"
            @change="handleSearch"
          >
            <el-option
              v-for="option in HOMEWORK_STATUS_OPTIONS"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
          <el-button
            type="primary"
            :icon="Search"
            data-testid="homework-search-btn"
            @click="handleSearch"
          >
            查询
          </el-button>
          <el-button
            :icon="RefreshLeft"
            :disabled="!hasActiveFilters"
            data-testid="homework-reset-btn"
            @click="handleReset"
          >
            重置
          </el-button>
        </div>
        <el-button
          type="primary"
          :icon="Plus"
          class="create-button"
          :disabled="!subjects.length || subjectLoading"
          data-testid="homework-create-btn"
          @click="openCreate"
        >
          新建作业
        </el-button>
      </div>
    </section>

    <!-- 列表 -->
    <section class="panel table-panel">
      <header class="panel-head">
        <div>
          <h3>
            作业列表
            <span v-if="pagination.total > 0" class="total-badge">共 {{ pagination.total }} 份</span>
          </h3>
          <p>
            数据来自后端 /api/homeworks（仅当前登录租户）· 草稿可编辑，发布后锁定题目版本并生成学生待提交记录
          </p>
        </div>
        <el-button
          :icon="Refresh"
          circle
          :loading="loading"
          aria-label="刷新作业列表"
          title="刷新"
          data-testid="homework-refresh-btn"
          @click="loadHomeworks"
        />
      </header>

      <!-- 科目加载失败 -->
      <div v-if="subjectError" class="state-block error-state" role="alert">
        <strong>科目选项加载失败</strong>
        <p>{{ subjectError }}</p>
        <el-button type="primary" :icon="Refresh" @click="reloadAll">重新加载</el-button>
      </div>

      <!-- 暂无启用科目 -->
      <div v-else-if="!subjectLoading && !subjects.length" class="state-block" data-testid="homework-no-subjects">
        <el-empty :image-size="96" description="暂无启用科目，请先到科目管理中创建并启用科目，再布置作业">
          <el-button type="primary" :icon="Plus" @click="router.push('/subjects')">
            前往科目管理
          </el-button>
        </el-empty>
      </div>

      <template v-else>
        <div v-if="loadError" class="state-block error-state" role="alert">
          <strong>作业列表加载失败</strong>
          <p>{{ loadError }}</p>
          <el-button type="primary" :icon="Refresh" @click="loadHomeworks">重新加载</el-button>
        </div>

        <template v-else>
          <div class="table-scroll">
            <el-table
              v-loading="loading || subjectLoading"
              :data="rows"
              class="homework-table"
              row-key="id"
              element-loading-text="正在加载作业列表…"
              data-testid="homework-table"
            >
              <el-table-column label="作业编码与标题" min-width="250" fixed="left">
                <template #default="{ row }">
                  <div class="title-cell">
                    <span class="homework-code">{{ row.homeworkCode }}</span>
                    <span class="homework-title">{{ row.title }}</span>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="科目" width="110">
                <template #default="{ row }">
                  <span class="subject-name">{{ row.subjectName || '—' }}</span>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="96">
                <template #default="{ row }">
                  <el-tag
                    size="small"
                    :type="homeworkStatusTagType(row.status)"
                    effect="light"
                  >
                    {{ homeworkStatusLabel(row.status) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="题量与总分" width="126">
                <template #default="{ row }">
                  <div class="meta-cell">
                    <span>{{ row.questionCount }} 题</span>
                    <span class="muted">满分 {{ row.totalScore }} 分</span>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="截止时间" width="150">
                <template #default="{ row }">
                  <span class="time-text" :class="{ 'due-empty': !row.dueAt }">
                    {{ formatDueAt(row.dueAt) }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="学生提交进度" width="188">
                <template #default="{ row }">
                  <div class="progress-cell">
                    <template v-if="row.submissionCount > 0">
                      <div class="progress-line">
                        <span>已提交 <strong>{{ row.submittedCount }}</strong> / {{ row.submissionCount }}</span>
                        <span class="muted">已批改 {{ row.gradedCount }}</span>
                      </div>
                      <el-progress
                        :percentage="Math.round((row.submittedCount / row.submissionCount) * 100)"
                        :stroke-width="6"
                        :show-text="false"
                        color="#4f46e5"
                      />
                    </template>
                    <span v-else class="muted">
                      {{ row.status === 'DRAFT' ? '草稿未发布，暂无提交记录' : '发布时无在读学生' }}
                    </span>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="更新时间" width="142">
                <template #default="{ row }">
                  <span class="time-text">{{ formatDateTime(row.updatedAt) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="308" fixed="right">
                <template #default="{ row }">
                  <div class="row-actions">
                    <el-button
                      link
                      type="primary"
                      :icon="View"
                      :data-testid="`homework-detail-${row.id}`"
                      @click="openDetail(row)"
                    >
                      详情
                    </el-button>
                    <el-button
                      v-if="row.status === 'DRAFT'"
                      link
                      type="primary"
                      :icon="EditPen"
                      :data-testid="`homework-edit-${row.id}`"
                      @click="openEdit(row)"
                    >
                      编辑
                    </el-button>
                    <el-button
                      v-if="row.status === 'DRAFT'"
                      link
                      type="success"
                      :icon="Promotion"
                      :loading="busyId === row.id"
                      :data-testid="`homework-publish-${row.id}`"
                      @click="handlePublish(row)"
                    >
                      发布
                    </el-button>
                    <el-button
                      v-if="row.status === 'PUBLISHED' || row.status === 'CLOSED'"
                      link
                      type="primary"
                      :icon="Tickets"
                      :data-testid="`homework-submissions-${row.id}`"
                      @click="openSubmissions(row)"
                    >
                      提交与批改
                    </el-button>
                    <el-button
                      v-if="row.status === 'PUBLISHED'"
                      link
                      type="warning"
                      :loading="busyId === row.id"
                      :data-testid="`homework-close-${row.id}`"
                      @click="handleClose(row)"
                    >
                      关闭
                    </el-button>
                    <el-button
                      v-if="row.status === 'DRAFT'"
                      link
                      type="danger"
                      :icon="Delete"
                      :loading="busyId === row.id"
                      :data-testid="`homework-delete-${row.id}`"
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
                    :image-size="88"
                    :description="hasActiveFilters ? '没有符合筛选条件的作业，试试调整条件或重置' : '暂无作业，点击右上角「新建作业」开始布置'"
                  />
                </div>
              </template>
            </el-table>
          </div>

          <div class="table-footnote">
            <span>
              状态流转：草稿 → 已发布 → 已关闭；仅草稿可编辑/删除，已发布作业请关闭后保留记录
            </span>
            <el-pagination
              v-model:current-page="pagination.page"
              v-model:page-size="pagination.size"
              :total="pagination.total"
              :page-sizes="PAGE_SIZES"
              :disabled="loading"
              layout="total, sizes, prev, pager, next, jumper"
              background
              small
              data-testid="homework-pagination"
              @current-change="handlePageChange"
              @size-change="handleSizeChange"
            />
          </div>
        </template>
      </template>
    </section>

    <!-- 新建 / 编辑对话框 -->
    <el-dialog
      v-model="formDialog.visible"
      :title="isEditMode ? '编辑作业草稿' : '新建作业草稿'"
      width="min(920px, calc(100vw - 24px))"
      top="4vh"
      :close-on-click-modal="false"
      class="homework-dialog"
      data-testid="homework-form-dialog"
    >
      <div v-if="submitError" class="submit-alert" role="alert">
        <el-alert :title="submitError" type="error" :closable="false" show-icon />
      </div>

      <div v-if="isEditMode && editingDetail" class="dialog-context">
        <span>
          <span class="context-label">作业编码</span>
          <strong>{{ editingDetail.homeworkCode }}</strong>
        </span>
        <span>
          <span class="context-label">所属科目</span>
          <strong>{{ editingDetail.subjectName || '—' }}</strong>
        </span>
        <span>
          <span class="context-label">当前状态</span>
          <el-tag size="small" type="info" effect="light">草稿</el-tag>
        </span>
        <p class="context-note">
          作业编码与所属科目创建后不可修改；草稿可反复调整题目与分值，发布后内容与题目版本将被锁定。
        </p>
      </div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="formRules"
        label-position="top"
        class="homework-form"
      >
        <div class="form-grid">
          <el-form-item v-if="!isEditMode" label="所属科目" prop="subjectId">
            <el-select
              v-model="form.subjectId"
              class="full-width"
              placeholder="请选择所属科目"
              filterable
              :loading="subjectLoading"
              data-testid="homework-form-subject"
              @change="handleFormSubjectChange"
            >
              <el-option
                v-for="subject in subjects"
                :key="subject.id"
                :label="`${subject.subjectName}（${subject.subjectCode}）`"
                :value="subject.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item v-if="!isEditMode" label="作业编码" prop="homeworkCode">
            <el-input
              v-model="form.homeworkCode"
              placeholder="如 HW-MATH-0001，租户内唯一"
              maxlength="64"
              clearable
              data-testid="homework-form-code"
            />
          </el-form-item>
          <el-form-item label="作业标题" prop="title">
            <el-input
              v-model="form.title"
              placeholder="如 有理数巩固练习"
              maxlength="200"
              clearable
              data-testid="homework-form-title"
            />
          </el-form-item>
          <el-form-item label="截止时间" prop="dueAt">
            <el-date-picker
              v-model="form.dueAt"
              class="full-width"
              type="datetime"
              placeholder="不选则不设截止时间"
              format="YYYY-MM-DD HH:mm"
              clearable
              data-testid="homework-form-due"
            />
          </el-form-item>
          <el-form-item label="作业说明" prop="description" class="form-item-full">
            <el-input
              v-model="form.description"
              type="textarea"
              :autosize="{ minRows: 2, maxRows: 5 }"
              placeholder="选填：作业范围、提交要求等说明"
              maxlength="5000"
              show-word-limit
              data-testid="homework-form-desc"
            />
          </el-form-item>
        </div>

        <section class="question-picker">
          <div class="picker-head">
            <div>
              <h4>作业题目与分值</h4>
              <p>
                仅可选择同学科已发布题目；发布时自动绑定题目当前发布版本，历史作业不受后续改题影响。
              </p>
            </div>
            <span class="picker-summary">
              已选 {{ form.items.length }} 题 · 总分
              {{ form.items.reduce((sum, item) => sum + (Number(item.score) || 0), 0) }} 分
            </span>
          </div>

          <el-form-item prop="items" class="items-form-item">
            <div class="question-add-row">
              <el-select
                v-model="questionToAdd"
                class="question-select"
                filterable
                clearable
                :loading="questionOptionsLoading"
                :disabled="typeof form.subjectId !== 'number' || questionOptionsLoading"
                :placeholder="
                  typeof form.subjectId !== 'number'
                    ? '请先选择所属科目'
                    : availableQuestionOptions.length
                      ? '搜索并选择要添加的已发布题目'
                      : '暂无可添加的已发布题目'
                "
                data-testid="homework-question-select"
              >
                <el-option
                  v-for="option in availableQuestionOptions"
                  :key="option.id"
                  :label="`${option.questionCode} · ${questionTypeLabel(option.questionType)} · ${option.stem}`"
                  :value="option.id"
                >
                  <div class="question-option">
                    <strong>{{ option.questionCode }}</strong>
                    <el-tag size="small" effect="plain">{{ questionTypeLabel(option.questionType) }}</el-tag>
                    <span class="question-option-stem">{{ option.stem }}</span>
                  </div>
                </el-option>
              </el-select>
              <el-button
                type="primary"
                plain
                :icon="Plus"
                :disabled="typeof questionToAdd !== 'number'"
                data-testid="homework-question-add-btn"
                @click="addQuestion"
              >
                添加题目
              </el-button>
            </div>

            <div v-if="questionOptionsError" class="inline-warning" role="alert">
              <el-icon><Warning /></el-icon>
              <span>{{ questionOptionsError }}</span>
              <el-button
                v-if="typeof form.subjectId === 'number'"
                link
                type="primary"
                @click="loadQuestionOptions(form.subjectId)"
              >
                重试
              </el-button>
            </div>
            <div
              v-else-if="typeof form.subjectId === 'number' && !questionOptionsLoading && !questionOptions.length"
              class="inline-warning"
              data-testid="homework-no-question-options"
            >
              <el-icon><Warning /></el-icon>
              <span>当前科目暂无已发布题目，请先到题库管理创建并发布题目后再布置作业。</span>
              <el-button link type="primary" @click="router.push('/ai-question')">前往题库管理</el-button>
            </div>

            <div v-if="!form.items.length" class="selected-empty">
              <el-empty :image-size="64" description="尚未添加题目，请从上方选择已发布题目加入作业" />
            </div>
            <div v-else class="selected-list">
              <article
                v-for="(item, index) in form.items"
                :key="item.questionId"
                class="selected-question"
                :data-testid="`homework-question-item-${item.questionId}`"
              >
                <div class="selected-index">{{ index + 1 }}</div>
                <div class="selected-body">
                  <div class="selected-meta">
                    <strong>{{ questionMeta(item.questionId)?.questionCode || `题目 #${item.questionId}` }}</strong>
                    <el-tag size="small" effect="light" type="primary">
                      {{ questionTypeLabel(questionMeta(item.questionId)?.questionType) }}
                    </el-tag>
                    <span class="muted">{{ questionVersionLabel(item.questionId) }}</span>
                  </div>
                  <p class="selected-stem">
                    {{ questionMeta(item.questionId)?.stem || '—' }}
                  </p>
                </div>
                <div class="selected-actions">
                  <label class="score-field">
                    <span>分值</span>
                    <el-input-number
                      v-model="item.score"
                      :min="1"
                      :max="100"
                      :step="1"
                      :precision="0"
                      controls-position="right"
                      size="small"
                      :data-testid="`homework-score-${item.questionId}`"
                      @change="formRef?.validateField('items').catch(() => undefined)"
                    />
                  </label>
                  <div class="order-buttons">
                    <el-button
                      size="small"
                      circle
                      :disabled="index === 0"
                      aria-label="上移题目"
                      @click="moveQuestion(index, -1)"
                    >
                      ↑
                    </el-button>
                    <el-button
                      size="small"
                      circle
                      :disabled="index === form.items.length - 1"
                      aria-label="下移题目"
                      @click="moveQuestion(index, 1)"
                    >
                      ↓
                    </el-button>
                    <el-button
                      size="small"
                      circle
                      type="danger"
                      plain
                      :icon="Delete"
                      aria-label="移除题目"
                      :data-testid="`homework-remove-question-${item.questionId}`"
                      @click="removeQuestion(index)"
                    />
                  </div>
                </div>
              </article>
            </div>
          </el-form-item>
        </section>
      </el-form>

      <template #footer>
        <div class="dialog-footer">
          <span class="footer-note">
            {{ isEditMode ? '保存后更新当前草稿' : '保存后生成草稿，发布前不会分配给学生' }}
          </span>
          <div class="footer-actions">
            <el-button :disabled="submitting" @click="formDialog.visible = false">取消</el-button>
            <el-button
              type="primary"
              :loading="submitting"
              data-testid="homework-form-submit-btn"
              @click="submitForm"
            >
              {{ isEditMode ? '保存修改' : '创建草稿' }}
            </el-button>
          </div>
        </div>
      </template>
    </el-dialog>

    <!-- 作业详情对话框 -->
    <el-dialog
      v-model="detailDialog.visible"
      title="作业详情"
      width="min(900px, calc(100vw - 24px))"
      top="5vh"
      class="homework-dialog"
      data-testid="homework-detail-dialog"
    >
      <div v-if="detailDialog.loading" class="dialog-loading">
        <el-skeleton :rows="6" animated />
      </div>
      <div v-else-if="detailDialog.error" class="state-block error-state" role="alert">
        <strong>作业详情加载失败</strong>
        <p>{{ detailDialog.error }}</p>
      </div>
      <div v-else-if="detailDialog.detail" class="detail-body">
        <header class="detail-head">
          <div>
            <div class="detail-title-line">
              <h3>{{ detailDialog.detail.title }}</h3>
              <el-tag
                size="small"
                :type="homeworkStatusTagType(detailDialog.detail.status)"
                effect="light"
              >
                {{ homeworkStatusLabel(detailDialog.detail.status) }}
              </el-tag>
            </div>
            <p class="detail-sub">
              <span class="homework-code">{{ detailDialog.detail.homeworkCode }}</span>
              <span>科目：{{ detailDialog.detail.subjectName || '—' }}</span>
              <span>截止：{{ formatDueAt(detailDialog.detail.dueAt) }}</span>
            </p>
            <p v-if="detailDialog.detail.description" class="detail-desc">
              {{ detailDialog.detail.description }}
            </p>
          </div>
        </header>

        <div class="stat-grid">
          <div class="stat-card">
            <span>题目数量</span>
            <strong>{{ detailDialog.detail.questionCount }} 题</strong>
          </div>
          <div class="stat-card">
            <span>作业总分</span>
            <strong>{{ detailDialog.detail.totalScore }} 分</strong>
          </div>
          <div class="stat-card">
            <span>待提交</span>
            <strong>{{ detailDialog.detail.pendingSubmitCount }} 人</strong>
          </div>
          <div class="stat-card">
            <span>待批改</span>
            <strong>{{ detailDialog.detail.pendingGradeCount }} 人</strong>
          </div>
          <div class="stat-card">
            <span>已批改</span>
            <strong>{{ detailDialog.detail.gradedCount }} 人</strong>
          </div>
        </div>

        <div class="detail-section-title">题目与参考答案（仅教师端可见）</div>
        <div class="detail-questions">
          <article
            v-for="(question, index) in detailDialog.detail.questions"
            :key="question.questionId"
            class="detail-question"
            :data-testid="`homework-detail-question-${question.questionId}`"
          >
            <header class="detail-question-head">
              <span class="selected-index">{{ index + 1 }}</span>
              <strong>{{ question.questionCode || `题目 #${question.questionId}` }}</strong>
              <el-tag size="small" effect="light" type="primary">
                {{ questionTypeLabel(question.questionType) }}
              </el-tag>
              <span class="score-chip">{{ question.score }} 分</span>
            </header>
            <p class="detail-stem">{{ question.stem || '—' }}</p>
            <div v-if="question.options.length" class="detail-options">
              <span
                v-for="option in question.options"
                :key="option.optionKey"
                class="detail-option"
              >
                {{ option.optionKey }}. {{ option.optionContent }}
              </span>
            </div>
            <div class="answer-box">
              <div>
                <span class="answer-label">参考答案</span>
                <span>{{ formatAnswerContent(question.questionType, question.answer) }}</span>
              </div>
              <div v-if="question.answer?.explanation">
                <span class="answer-label">解析</span>
                <span>{{ question.answer.explanation }}</span>
              </div>
              <div v-if="question.answer?.scoringRubric">
                <span class="answer-label">评分标准</span>
                <span>{{ question.answer.scoringRubric }}</span>
              </div>
              <div v-if="answerScoringPoints(question).length">
                <span class="answer-label">评分要点</span>
                <span>{{ answerScoringPoints(question).join('；') }}</span>
              </div>
            </div>
          </article>
        </div>
      </div>
    </el-dialog>

    <!-- 提交列表与人工批改对话框 -->
    <el-dialog
      v-model="submissionsVisible"
      :title="gradingActive ? '人工批改' : '学生提交与批改'"
      width="min(980px, calc(100vw - 24px))"
      top="4vh"
      :close-on-click-modal="false"
      class="homework-dialog"
      data-testid="homework-submissions-dialog"
      @closed="handleSubmissionsClosed"
    >
      <template v-if="gradingActive">
        <div class="grading-toolbar">
          <el-button :icon="ArrowLeft" :disabled="gradingSubmitting" @click="backToSubmissions">
            返回提交列表
          </el-button>
          <span v-if="activeHomework" class="grading-context">
            {{ activeHomework.title }} · {{ activeHomework.homeworkCode }}
          </span>
        </div>

        <div v-if="gradingLoading" class="dialog-loading">
          <el-skeleton :rows="7" animated />
        </div>
        <div v-else-if="gradingError && !gradingDetail" class="state-block error-state" role="alert">
          <strong>提交详情加载失败</strong>
          <p>{{ gradingError }}</p>
          <el-button type="primary" @click="backToSubmissions">返回提交列表</el-button>
        </div>
        <div v-else-if="gradingDetail" class="grading-body">
          <el-alert v-if="gradingError" :title="gradingError" type="error" :closable="false" show-icon />

          <header class="grading-head">
            <div>
              <h3>
                {{ gradingDetail.studentName || '未知学生' }}
                <span class="muted">（{{ gradingDetail.studentNo || '—' }}）</span>
              </h3>
              <p class="detail-sub">
                <span>作业：{{ gradingDetail.homeworkTitle }}</span>
                <span>科目：{{ gradingDetail.subjectName || '—' }}</span>
                <span>提交时间：{{ formatDateTime(gradingDetail.submittedAt) }}</span>
                <span v-if="gradingDetail.gradedAt">
                  批改时间：{{ formatDateTime(gradingDetail.gradedAt) }}
                </span>
              </p>
            </div>
            <div class="grading-score">
              <el-tag
                size="small"
                :type="submissionStatusTagType(gradingDetail.status)"
                effect="light"
              >
                {{ submissionStatusLabel(gradingDetail.status) }}
              </el-tag>
              <strong v-if="gradingDetail.status === 'GRADED'">
                {{ gradingDetail.totalScore ?? 0 }} / {{ gradingDetail.homeworkTotalScore }} 分
              </strong>
            </div>
          </header>

          <el-alert
            v-if="gradingDetail.status === 'PENDING_SUBMIT'"
            title="学生尚未提交作业，暂不可批改；待学生提交后提交状态会变为「待批改」。"
            type="info"
            :closable="false"
            show-icon
            data-testid="homework-grading-pending-submit"
          />

          <div class="grading-questions">
            <article
              v-for="(answer, index) in gradingDetail.answers"
              :key="answer.questionId"
              class="grading-question"
              :data-testid="`homework-grading-question-${answer.questionId}`"
            >
              <header class="detail-question-head">
                <span class="selected-index">{{ index + 1 }}</span>
                <strong>{{ answer.questionCode || `题目 #${answer.questionId}` }}</strong>
                <el-tag size="small" effect="light" type="primary">
                  {{ questionTypeLabel(answer.questionType) }}
                </el-tag>
                <span class="score-chip">满分 {{ answer.maxScore }} 分</span>
              </header>
              <p class="detail-stem">{{ answer.stem || '—' }}</p>
              <div v-if="answer.options.length" class="detail-options">
                <span
                  v-for="option in answer.options"
                  :key="option.optionKey"
                  class="detail-option"
                >
                  {{ option.optionKey }}. {{ option.optionContent }}
                </span>
              </div>

              <div class="student-answer-box">
                <span class="answer-label">学生作答</span>
                <div class="student-answer-text">
                  {{ formatStudentAnswer(answer.answerContent) }}
                </div>
              </div>

              <div class="answer-box">
                <div>
                  <span class="answer-label">参考答案</span>
                  <span>{{ formatAnswerContent(answer.questionType, answer.answer) }}</span>
                </div>
                <div v-if="answer.answer?.explanation">
                  <span class="answer-label">解析</span>
                  <span>{{ answer.answer.explanation }}</span>
                </div>
                <div v-if="answer.answer?.scoringRubric">
                  <span class="answer-label">评分标准</span>
                  <span>{{ answer.answer.scoringRubric }}</span>
                </div>
                <div v-if="answerScoringPoints(answer).length">
                  <span class="answer-label">评分要点</span>
                  <span>{{ answerScoringPoints(answer).join('；') }}</span>
                </div>
              </div>

              <div class="grade-row">
                <label class="grade-field grade-score-field">
                  <span>本题得分（0-{{ answer.maxScore }}）</span>
                  <el-input-number
                    v-model="gradeForm.answers[index].score"
                    :min="0"
                    :max="answer.maxScore"
                    :step="1"
                    :precision="0"
                    :disabled="!gradingEditable"
                    controls-position="right"
                    :data-testid="`homework-grade-score-${answer.questionId}`"
                  />
                </label>
                <label class="grade-field grade-comment-field">
                  <span>本题批注（选填）</span>
                  <el-input
                    v-model="gradeForm.answers[index].comment"
                    type="textarea"
                    :autosize="{ minRows: 2, maxRows: 4 }"
                    maxlength="1000"
                    :disabled="!gradingEditable"
                    placeholder="针对本题的批改说明"
                    :data-testid="`homework-grade-comment-${answer.questionId}`"
                  />
                </label>
              </div>
            </article>
          </div>

          <section class="overall-grade">
            <label class="grade-field">
              <span>教师总评（选填）</span>
              <el-input
                v-model="gradeForm.teacherComment"
                type="textarea"
                :autosize="{ minRows: 2, maxRows: 4 }"
                maxlength="2000"
                show-word-limit
                :disabled="!gradingEditable"
                placeholder="整体表现、建议与鼓励"
                data-testid="homework-grade-total-comment"
              />
            </label>
          </section>

          <div v-if="gradingEditable" class="grading-submit-bar">
            <span>请为全部题目评分后提交；提交后批改结果将锁定并反馈给学生。</span>
            <el-button
              type="primary"
              :icon="CircleCheck"
              :loading="gradingSubmitting"
              data-testid="homework-grade-submit-btn"
              @click="submitGrade"
            >
              提交批改
            </el-button>
          </div>
          <div v-else class="grading-readonly-note">
            <el-icon><CircleCheck /></el-icon>
            <span v-if="gradingDetail.status === 'GRADED'">
              该提交已完成人工批改，结果已对学生可见，不可重复批改。
            </span>
            <span v-else>学生提交后才能进行人工批改。</span>
          </div>
        </div>
      </template>

      <template v-else>
        <div class="submissions-head">
          <div>
            <h3>{{ activeHomework?.title || '作业提交' }}</h3>
            <p class="detail-sub">
              <span class="homework-code">{{ activeHomework?.homeworkCode }}</span>
              <span>科目：{{ activeHomework?.subjectName || '—' }}</span>
              <span>满分：{{ activeHomework?.totalScore ?? 0 }} 分</span>
            </p>
          </div>
          <el-tag
            v-if="activeHomework"
            size="small"
            :type="homeworkStatusTagType(activeHomework.status)"
            effect="light"
          >
            {{ homeworkStatusLabel(activeHomework.status) }}
          </el-tag>
        </div>

        <div class="submission-filter-bar">
          <el-input
            v-model="submissionFilters.studentKeyword"
            class="submission-keyword"
            placeholder="学生姓名 / 学号"
            :prefix-icon="Search"
            clearable
            maxlength="64"
            data-testid="homework-submission-keyword"
            @keyup.enter="handleSubmissionSearch"
            @clear="handleSubmissionSearch"
          />
          <el-select
            v-model="submissionFilters.status"
            class="submission-status-filter"
            placeholder="全部提交状态"
            clearable
            value-on-clear=""
            data-testid="homework-submission-status-filter"
            @change="handleSubmissionSearch"
          >
            <el-option
              v-for="option in SUBMISSION_STATUS_OPTIONS"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
          <el-button type="primary" :icon="Search" @click="handleSubmissionSearch">查询</el-button>
          <el-button :icon="RefreshLeft" @click="handleSubmissionReset">重置</el-button>
        </div>

        <div v-if="submissionsError" class="state-block error-state" role="alert">
          <strong>提交列表加载失败</strong>
          <p>{{ submissionsError }}</p>
          <el-button type="primary" :icon="Refresh" @click="loadSubmissions">重新加载</el-button>
        </div>
        <template v-else>
          <div class="table-scroll">
            <el-table
              v-loading="submissionsLoading"
              :data="submissionRows"
              class="submission-table"
              row-key="id"
              element-loading-text="正在加载提交列表…"
              data-testid="homework-submission-table"
            >
              <el-table-column label="学生" min-width="160">
                <template #default="{ row }">
                  <div class="student-cell">
                    <strong>{{ row.studentName || '—' }}</strong>
                    <span class="muted">{{ row.studentNo || '—' }}</span>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="提交状态" width="110">
                <template #default="{ row }">
                  <el-tag
                    size="small"
                    :type="submissionStatusTagType(row.status)"
                    effect="light"
                  >
                    {{ submissionStatusLabel(row.status) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="提交时间" width="146">
                <template #default="{ row }">
                  <span class="time-text">{{ formatDateTime(row.submittedAt) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="批改时间" width="146">
                <template #default="{ row }">
                  <span class="time-text">{{ formatDateTime(row.gradedAt) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="得分" width="105">
                <template #default="{ row }">
                  <strong v-if="row.status === 'GRADED'">
                    {{ row.totalScore ?? 0 }} / {{ activeHomework?.totalScore ?? 0 }}
                  </strong>
                  <span v-else class="muted">—</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="122" fixed="right">
                <template #default="{ row }">
                  <el-button
                    link
                    type="primary"
                    :icon="row.status === 'PENDING_GRADE' ? EditPen : View"
                    :data-testid="`homework-grade-open-${row.id}`"
                    @click="openGrading(row)"
                  >
                    {{ row.status === 'PENDING_GRADE' ? '批改' : row.status === 'GRADED' ? '查看' : '查看' }}
                  </el-button>
                </template>
              </el-table-column>
              <template #empty>
                <div class="empty-state">
                  <el-empty :image-size="76" description="暂无符合条件的提交记录" />
                </div>
              </template>
            </el-table>
          </div>
          <div class="table-footnote submission-footnote">
            <span>提交状态：待提交 → 待批改 → 已批改；仅待批改记录支持人工评分</span>
            <el-pagination
              v-model:current-page="submissionPagination.page"
              v-model:page-size="submissionPagination.size"
              :total="submissionPagination.total"
              :page-sizes="PAGE_SIZES"
              :disabled="submissionsLoading"
              layout="total, sizes, prev, pager, next"
              background
              small
              data-testid="homework-submission-pagination"
              @current-change="handleSubmissionPageChange"
              @size-change="handleSubmissionSizeChange"
            />
          </div>
        </template>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.homework-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-width: 0;
}

.panel {
  min-width: 0;
  padding: 20px 22px;
  background: #ffffff;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

/* ============ 顶部提示 ============ */
.ai-hint {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  padding: 12px 16px;
  color: #4338ca;
  font-size: 12.5px;
  line-height: 1.65;
  background: linear-gradient(90deg, #eef2ff 0%, #f8f9ff 100%);
  border: 1px solid #e0e7ff;
  border-radius: 14px;
}

.ai-hint-icon {
  flex-shrink: 0;
  margin-top: 2px;
  font-size: 16px;
}

.ai-hint-text {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 8px;
  min-width: 0;
}

.ai-hint-text strong {
  color: #312e81;
  font-size: 13px;
}

.ai-hint-text code {
  padding: 1px 5px;
  font-size: 11.5px;
  background: rgba(79, 70, 229, 0.08);
  border-radius: 5px;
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

.filter-subject {
  width: 200px;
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
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin: 0;
  color: var(--ink-900);
  font-size: 16px;
  font-weight: 700;
}

.total-badge {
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

.homework-table {
  min-width: 1260px;
  --el-table-border-color: #eef2f7;
  --el-table-header-bg-color: #f8f9fc;
  --el-table-header-text-color: #64748b;
  --el-table-row-hover-bg-color: #fafbff;
  --el-table-bg-color: transparent;
  --el-table-tr-bg-color: transparent;
}

.homework-table :deep(th.el-table__cell) {
  font-size: 12px;
  font-weight: 600;
}

.homework-table :deep(td.el-table__cell) {
  color: var(--ink-700);
  font-size: 13px;
}

.homework-table :deep(.el-table__empty-block) {
  min-height: 220px;
}

.title-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.homework-code {
  color: #4338ca;
  font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', monospace;
  font-size: 12px;
  font-weight: 600;
  word-break: break-all;
}

.homework-title {
  color: var(--ink-900);
  font-size: 13px;
  font-weight: 600;
  line-height: 1.45;
  word-break: break-word;
}

.subject-name {
  color: var(--ink-700);
  font-weight: 500;
}

.meta-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 12.5px;
}

.muted {
  color: var(--ink-400);
  font-size: 12px;
}

.time-text {
  color: var(--ink-500);
  font-size: 12.5px;
  white-space: nowrap;
}

.due-empty {
  color: var(--ink-400);
}

.progress-cell {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.progress-line {
  display: flex;
  gap: 8px;
  align-items: baseline;
  justify-content: space-between;
  font-size: 12px;
}

.progress-line strong {
  color: var(--ink-900);
}

.row-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 4px;
  align-items: center;
}

.row-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.empty-state {
  padding: 12px 0;
}

.table-footnote {
  display: flex;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
  padding-top: 14px;
  color: var(--ink-400);
  font-size: 12px;
}

.table-footnote :deep(.el-pagination) {
  flex-wrap: wrap;
  row-gap: 8px;
}

.state-block {
  padding: 44px 20px;
  text-align: center;
}

.state-block strong {
  display: block;
  margin-bottom: 6px;
  color: var(--ink-900);
  font-size: 15px;
}

.state-block p {
  margin: 0 0 14px;
  color: var(--ink-500);
  font-size: 13px;
}

.error-state {
  background: #fff7f8;
  border: 1px dashed #fecdd3;
  border-radius: 14px;
}

/* ============ 对话框与表单 ============ */
.submit-alert {
  margin-bottom: 14px;
}

.dialog-context {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 22px;
  align-items: center;
  padding: 11px 14px;
  margin-bottom: 16px;
  font-size: 12.5px;
  background: #f8f9fc;
  border: 1px solid #eef2f7;
  border-radius: 12px;
}

.context-label {
  margin-right: 6px;
  color: var(--ink-400);
}

.context-note {
  flex-basis: 100%;
  margin: 0;
  color: var(--ink-500);
  font-size: 12px;
  line-height: 1.6;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 2px 16px;
}

.form-item-full {
  grid-column: 1 / -1;
}

.full-width {
  width: 100%;
}

.homework-form :deep(.el-form-item__label) {
  color: var(--ink-700);
  font-size: 12.5px;
  font-weight: 600;
}

.question-picker {
  padding: 16px;
  margin-top: 4px;
  background: #fbfcfe;
  border: 1px solid #e8ecf5;
  border-radius: 14px;
}

.picker-head {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 12px;
}

.picker-head h4 {
  margin: 0 0 4px;
  color: var(--ink-900);
  font-size: 14px;
  font-weight: 700;
}

.picker-head p {
  margin: 0;
  color: var(--ink-400);
  font-size: 12px;
  line-height: 1.55;
}

.picker-summary {
  flex-shrink: 0;
  padding: 4px 10px;
  color: var(--brand-600);
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
  background: var(--brand-50);
  border-radius: 999px;
}

.items-form-item {
  margin-bottom: 0;
}

.items-form-item :deep(.el-form-item__content) {
  display: block;
}

.question-add-row {
  display: flex;
  gap: 10px;
  align-items: center;
}

.question-select {
  flex: 1;
  min-width: 0;
}

.question-option {
  display: flex;
  gap: 8px;
  align-items: center;
  min-width: 0;
}

.question-option-stem {
  overflow: hidden;
  color: var(--ink-500);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.inline-warning {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  padding: 9px 12px;
  margin-top: 10px;
  color: #92400e;
  font-size: 12.5px;
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 10px;
}

.selected-empty {
  padding: 6px 0 0;
}

.selected-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 12px;
}

.selected-question {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 12px;
  background: #ffffff;
  border: 1px solid #e8ecf5;
  border-radius: 12px;
}

.selected-index {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  color: var(--brand-600);
  font-size: 12px;
  font-weight: 700;
  background: var(--brand-50);
  border-radius: 8px;
}

.selected-body {
  flex: 1;
  min-width: 0;
}

.selected-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 8px;
  align-items: center;
  margin-bottom: 5px;
}

.selected-stem {
  display: -webkit-box;
  margin: 0;
  overflow: hidden;
  color: var(--ink-700);
  font-size: 12.5px;
  line-height: 1.55;
  word-break: break-word;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.selected-actions {
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: flex-end;
  flex-shrink: 0;
}

.score-field {
  display: flex;
  gap: 6px;
  align-items: center;
  color: var(--ink-500);
  font-size: 12px;
  white-space: nowrap;
}

.score-field :deep(.el-input-number) {
  width: 96px;
}

.order-buttons {
  display: flex;
  gap: 4px;
}

.order-buttons :deep(.el-button + .el-button) {
  margin-left: 0;
}

.dialog-footer {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
}

.footer-note {
  color: var(--ink-400);
  font-size: 12px;
}

.footer-actions {
  display: flex;
  gap: 8px;
  margin-left: auto;
}

.dialog-loading {
  padding: 14px 4px;
}

/* ============ 详情 ============ */
.detail-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.detail-title-line {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.detail-title-line h3 {
  margin: 0;
  color: var(--ink-900);
  font-size: 17px;
  font-weight: 700;
}

.detail-sub {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 14px;
  margin: 6px 0 0;
  color: var(--ink-500);
  font-size: 12px;
  line-height: 1.6;
}

.detail-desc {
  margin: 8px 0 0;
  padding: 10px 12px;
  color: var(--ink-700);
  font-size: 12.5px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
  background: #f8f9fc;
  border-radius: 10px;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 10px;
}

.stat-card {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 10px 12px;
  background: #f8f9fc;
  border: 1px solid #eef2f7;
  border-radius: 11px;
}

.stat-card span {
  color: var(--ink-400);
  font-size: 11.5px;
}

.stat-card strong {
  color: var(--ink-900);
  font-size: 14px;
}

.detail-section-title {
  margin-top: 4px;
  color: var(--ink-700);
  font-size: 13px;
  font-weight: 700;
}

.detail-questions,
.grading-questions {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.detail-question,
.grading-question {
  padding: 14px;
  background: #ffffff;
  border: 1px solid #e8ecf5;
  border-radius: 13px;
}

.detail-question-head {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
  align-items: center;
  margin-bottom: 8px;
  color: var(--ink-900);
  font-size: 13px;
}

.score-chip {
  margin-left: auto;
  padding: 2px 8px;
  color: #92400e;
  font-size: 11.5px;
  font-weight: 600;
  white-space: nowrap;
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 999px;
}

.detail-stem {
  margin: 0 0 10px;
  color: var(--ink-900);
  font-size: 13.5px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

.detail-options {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 12px;
  margin-bottom: 10px;
}

.detail-option {
  padding: 4px 9px;
  color: var(--ink-700);
  font-size: 12.5px;
  line-height: 1.5;
  word-break: break-word;
  background: #f8f9fc;
  border-radius: 8px;
}

.answer-box {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px 12px;
  color: var(--ink-700);
  font-size: 12.5px;
  line-height: 1.65;
  word-break: break-word;
  background: #f5f8ff;
  border: 1px solid #e0e7ff;
  border-radius: 10px;
}

.answer-label {
  display: inline-block;
  min-width: 62px;
  margin-right: 6px;
  color: var(--brand-600);
  font-size: 11.5px;
  font-weight: 600;
}

/* ============ 提交与批改 ============ */
.submissions-head,
.grading-head {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 12px;
}

.submissions-head h3,
.grading-head h3 {
  margin: 0;
  color: var(--ink-900);
  font-size: 16px;
  font-weight: 700;
}

.submission-filter-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  padding: 12px;
  margin-bottom: 12px;
  background: #f8f9fc;
  border: 1px solid #eef2f7;
  border-radius: 12px;
}

.submission-filter-bar :deep(.el-button + .el-button) {
  margin-left: 0;
}

.submission-keyword {
  width: 210px;
}

.submission-status-filter {
  width: 160px;
}

.submission-table {
  min-width: 820px;
  --el-table-border-color: #eef2f7;
  --el-table-header-bg-color: #f8f9fc;
  --el-table-header-text-color: #64748b;
  --el-table-row-hover-bg-color: #fafbff;
}

.submission-table :deep(th.el-table__cell) {
  font-size: 12px;
  font-weight: 600;
}

.student-cell {
  display: flex;
  flex-direction: column;
  gap: 1px;
  font-size: 13px;
}

.submission-footnote {
  padding-top: 12px;
}

.grading-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 12px;
  align-items: center;
  margin-bottom: 12px;
}

.grading-context {
  color: var(--ink-500);
  font-size: 12px;
}

.grading-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.grading-score {
  display: flex;
  flex-direction: column;
  gap: 4px;
  align-items: flex-end;
  flex-shrink: 0;
}

.grading-score strong {
  color: var(--brand-600);
  font-size: 15px;
  white-space: nowrap;
}

.student-answer-box {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  padding: 10px 12px;
  margin-bottom: 8px;
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 10px;
}

.student-answer-text {
  flex: 1;
  min-width: 0;
  color: var(--ink-900);
  font-size: 13px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}

.grade-row {
  display: grid;
  grid-template-columns: 200px minmax(0, 1fr);
  gap: 12px;
  margin-top: 10px;
}

.grade-field {
  display: flex;
  flex-direction: column;
  gap: 5px;
  color: var(--ink-500);
  font-size: 12px;
  font-weight: 500;
}

.grade-score-field :deep(.el-input-number) {
  width: 100%;
}

.overall-grade {
  padding: 12px;
  background: #f8f9fc;
  border: 1px solid #eef2f7;
  border-radius: 12px;
}

.grading-submit-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px;
  color: var(--ink-500);
  font-size: 12px;
  background: #eef2ff;
  border-radius: 12px;
}

.grading-readonly-note {
  display: flex;
  gap: 7px;
  align-items: center;
  padding: 10px 12px;
  color: #047857;
  font-size: 12.5px;
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
  border-radius: 10px;
}

/* 对话框全局覆盖（Element Plus 弹层挂载在 body） */
:global(.homework-dialog) {
  --el-dialog-border-radius: 16px;
  overflow: hidden;
}

:global(.homework-dialog .el-dialog__header) {
  padding: 18px 22px 14px;
  margin-right: 0;
  border-bottom: 1px solid #eef2f7;
}

:global(.homework-dialog .el-dialog__title) {
  color: var(--ink-900);
  font-size: 16px;
  font-weight: 700;
}

:global(.homework-dialog .el-dialog__body) {
  max-height: min(72vh, 760px);
  padding: 18px 22px;
  overflow-y: auto;
}

:global(.homework-dialog .el-dialog__footer) {
  padding: 12px 22px 16px;
  border-top: 1px solid #eef2f7;
}

:global(.homework-dialog .el-dialog__headerbtn) {
  top: 12px;
  right: 14px;
}

/* ============ 响应式 ============ */
@media (max-width: 900px) {
  .stat-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .grade-row {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 720px) {
  .panel {
    padding: 14px;
    border-radius: 16px;
  }

  .filter-bar {
    flex-direction: column;
    align-items: stretch;
  }

  .filter-fields {
    display: grid;
    grid-template-columns: 1fr;
    gap: 8px;
  }

  .filter-keyword,
  .filter-subject,
  .filter-select {
    width: 100%;
  }

  .create-button {
    width: 100%;
  }

  .panel-head {
    align-items: center;
  }

  .table-footnote {
    flex-direction: column;
    align-items: flex-start;
  }

  .table-footnote :deep(.el-pagination) {
    justify-content: flex-start;
  }

  .form-grid {
    grid-template-columns: 1fr;
  }

  .question-picker {
    padding: 12px;
  }

  .picker-head {
    flex-direction: column;
  }

  .question-add-row {
    flex-direction: column;
    align-items: stretch;
  }

  .question-select {
    width: 100%;
  }

  .selected-question {
    flex-wrap: wrap;
  }

  .selected-body {
    flex: 1 1 calc(100% - 40px);
  }

  .selected-actions {
    flex: 1 1 100%;
    flex-direction: row;
    align-items: center;
    justify-content: space-between;
    padding-left: 38px;
  }

  .detail-question-head .score-chip {
    margin-left: 0;
  }

  .stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .submissions-head,
  .grading-head {
    flex-direction: column;
  }

  .grading-score {
    flex-direction: row;
    align-items: center;
  }

  .submission-filter-bar {
    display: grid;
    grid-template-columns: 1fr;
  }

  .submission-keyword,
  .submission-status-filter {
    width: 100%;
  }

  .student-answer-box {
    flex-direction: column;
    gap: 4px;
  }

  .footer-note {
    flex-basis: 100%;
  }

  .footer-actions {
    width: 100%;
    margin-left: 0;
  }

  .footer-actions :deep(.el-button) {
    flex: 1;
  }

  :global(.homework-dialog .el-dialog__header) {
    padding: 15px 16px 11px;
  }

  :global(.homework-dialog .el-dialog__body) {
    max-height: 74vh;
    padding: 14px 16px;
  }

  :global(.homework-dialog .el-dialog__footer) {
    padding: 10px 16px 14px;
  }
}
</style>
