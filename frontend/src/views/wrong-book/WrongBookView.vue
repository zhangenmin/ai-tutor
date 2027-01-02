<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh, RefreshLeft, Search, View } from '@element-plus/icons-vue'
import { fetchKnowledgePointTree } from '@/api/knowledgePoints'
import { fetchStudents } from '@/api/students'
import { fetchSubjects } from '@/api/subjects'
import {
  addWrongQuestionReview,
  fetchWrongQuestion,
  fetchWrongQuestionReviews,
  fetchWrongQuestions,
  updateWrongQuestionMastery,
} from '@/api/wrongQuestions'
import { useUserStore } from '@/stores/user'
import type {
  KnowledgePointNode,
  MasteryStatus,
  Student,
  Subject,
  WrongQuestionDetail,
  WrongQuestionItem,
  WrongQuestionQuery,
  WrongQuestionReview,
  WrongQuestionReviewPayload,
} from '@/types/api'
import { getErrorMessage } from '@/utils/error'
import { formatDateTime, formatStudentAnswer } from '@/utils/homework'
import { questionTypeLabel } from '@/utils/question'

const userStore = useUserStore()
const isStudent = computed(() => userStore.profile?.roleCode === 'STUDENT')
const MASTERY_OPTIONS: Array<{ value: MasteryStatus; label: string }> = [
  { value: 'UNMASTERED', label: '未掌握' },
  { value: 'MASTERED', label: '已掌握' },
]
const masteryLabel = (status: MasteryStatus) => status === 'MASTERED' ? '已掌握' : '未掌握'
const masteryTagType = (status: MasteryStatus) => status === 'MASTERED' ? 'success' : 'warning'

const filters = reactive<Omit<WrongQuestionQuery, 'page' | 'size'>>({ keyword: '' })
const page = reactive({ page: 1, size: 10, total: 0 })
const rows = ref<WrongQuestionItem[]>([])
const loading = ref(false)
const listError = ref('')
const filterError = ref('')
const subjects = ref<Subject[]>([])
const points = ref<Array<{ id: number; label: string }>>([])
const students = ref<Student[]>([])
const studentLoading = ref(false)
const pointLoading = ref(false)
const hasFilters = computed(() => Boolean(filters.keyword || filters.subjectId || filters.knowledgePointId || filters.studentId || filters.masteryStatus))
let listRequest = 0
let subjectRequest = 0
let pointRequest = 0
let studentRequest = 0

async function loadSubjects() {
  const request = ++subjectRequest
  const all = [] as Subject[]
  try {
    for (let current = 1; ; current++) {
      const result = await fetchSubjects({ page: current, size: 100 })
      if (request !== subjectRequest) return
      all.push(...result.records)
      if (!result.records.length || all.length >= result.total) break
    }
    if (request === subjectRequest) subjects.value = all
  } catch (error) {
    if (request === subjectRequest) filterError.value = getErrorMessage(error, '科目选项加载失败')
  }
}

function flattenPoints(nodes: KnowledgePointNode[], prefix = ''): Array<{ id: number; label: string }> {
  return nodes.flatMap((node) => {
    const label = prefix ? `${prefix} / ${node.pointName}` : node.pointName
    return [{ id: node.id, label }, ...flattenPoints(node.children ?? [], label)]
  })
}

async function loadPoints() {
  const request = ++pointRequest
  const subjectId = filters.subjectId
  points.value = []
  pointLoading.value = Boolean(subjectId)
  if (!subjectId) return
  try {
    const result = await fetchKnowledgePointTree({ subjectId })
    if (request === pointRequest) points.value = flattenPoints(result)
  } catch (error) {
    if (request === pointRequest) filterError.value = getErrorMessage(error, '知识点选项加载失败')
  } finally {
    if (request === pointRequest) pointLoading.value = false
  }
}

async function searchStudents(keyword = '') {
  if (isStudent.value) return
  const request = ++studentRequest
  studentLoading.value = true
  try {
    const result = await fetchStudents({ page: 1, size: 100, keyword })
    if (request !== studentRequest) return
    const selected = students.value.find((student) => student.id === filters.studentId)
    students.value = selected && !result.records.some((student) => student.id === selected.id)
      ? [selected, ...result.records] : result.records
  } catch (error) {
    if (request === studentRequest) filterError.value = getErrorMessage(error, '学生选项加载失败')
  } finally {
    if (request === studentRequest) studentLoading.value = false
  }
}

async function loadFilters() {
  filterError.value = ''
  await Promise.all([
    loadSubjects(),
    loadPoints(),
    searchStudents(),
  ])
}

async function loadRows() {
  const request = ++listRequest
  loading.value = true
  listError.value = ''
  try {
    const result = await fetchWrongQuestions(isStudent.value, {
      ...filters,
      subjectId: filters.subjectId || undefined,
      knowledgePointId: filters.knowledgePointId || undefined,
      studentId: filters.studentId || undefined,
      masteryStatus: filters.masteryStatus || undefined,
      keyword: filters.keyword?.trim() || undefined,
      page: page.page, size: page.size,
    })
    if (request !== listRequest) return
    page.total = result.total
    rows.value = result.records
    if (!result.records.length && result.total > 0 && page.page > 1) {
      page.page = Math.max(1, Math.ceil(result.total / page.size))
      await loadRows()
    }
  } catch (error) {
    if (request !== listRequest) return
    listError.value = getErrorMessage(error, '错题列表加载失败')
    rows.value = []
    page.total = 0
  } finally {
    if (request === listRequest) loading.value = false
  }
}

function search() {
  page.page = 1
  void loadRows()
}

function changeSubject() {
  filters.knowledgePointId = undefined
  void loadPoints()
  search()
}

function reset() {
  Object.assign(filters, { keyword: '', subjectId: undefined, knowledgePointId: undefined, studentId: undefined, masteryStatus: undefined })
  void loadFilters()
  search()
}

function changePage(value: number) {
  if (value === page.page) return
  page.page = value
  void loadRows()
}

function changeSize(value: number) {
  page.size = value
  search()
}

const visible = ref(false)
const selectedId = ref<number | null>(null)
const detail = ref<WrongQuestionDetail | null>(null)
const detailLoading = ref(false)
const detailError = ref('')
const reviews = ref<WrongQuestionReview[]>([])
const reviewPage = reactive({ page: 1, size: 10, total: 0 })
const reviewLoading = ref(false)
const reviewError = ref('')
const saving = ref(false)
const saveError = ref('')
const draft = reactive({ note: '', errorReason: '', masteryStatus: 'UNMASTERED' as MasteryStatus })
const pendingReviews = new Map<number, WrongQuestionReviewPayload>()

function pendingReviewKey(id: number) {
  const profile = userStore.profile
  return `ai-tutor-pending-review:${profile?.tenantId}:${profile?.id}:${id}`
}

function getPendingReview(id: number): WrongQuestionReviewPayload | undefined {
  const cached = pendingReviews.get(id)
  if (cached) return cached
  try {
    const raw = sessionStorage.getItem(pendingReviewKey(id))
    if (!raw) return
    const value: Partial<WrongQuestionReviewPayload> = JSON.parse(raw)
    if (typeof value.requestId !== 'string' || !/^[\da-f]{8}-[\da-f]{4}-[\da-f]{4}-[\da-f]{4}-[\da-f]{12}$/i.test(value.requestId)
      || typeof value.note !== 'string' || !value.note.trim() || value.note.length > 2000
      || (value.errorReason !== null && (typeof value.errorReason !== 'string' || value.errorReason.length > 500))
      || (value.masteryStatus !== 'UNMASTERED' && value.masteryStatus !== 'MASTERED')) return
    const payload = value as WrongQuestionReviewPayload
    pendingReviews.set(id, payload)
    return payload
  } catch {
    // 会话存储不可用时，当前页面仍可通过内存重试。
  }
}

function setPendingReview(id: number, payload?: WrongQuestionReviewPayload) {
  if (payload) pendingReviews.set(id, payload)
  else pendingReviews.delete(id)
  try {
    if (payload) sessionStorage.setItem(pendingReviewKey(id), JSON.stringify(payload))
    else sessionStorage.removeItem(pendingReviewKey(id))
  } catch {
    // 会话存储不可用时使用当前页面的内存状态。
  }
}
let detailRequest = 0
let reviewRequest = 0

async function loadDetail(resetDraft = false) {
  const id = selectedId.value
  if (id === null) return
  const request = ++detailRequest
  detailLoading.value = true
  detailError.value = ''
  try {
    const result = await fetchWrongQuestion(isStudent.value, id)
    if (request !== detailRequest) return
    detail.value = result
    if (resetDraft && !getPendingReview(id) && !draft.note.trim()) draft.masteryStatus = result.masteryStatus
  } catch (error) {
    if (request === detailRequest) detailError.value = getErrorMessage(error, '错题详情加载失败')
  } finally {
    if (request === detailRequest) detailLoading.value = false
  }
}

async function loadReviews() {
  const id = selectedId.value
  if (id === null) return
  const request = ++reviewRequest
  reviewLoading.value = true
  reviewError.value = ''
  try {
    const result = await fetchWrongQuestionReviews(isStudent.value, id, reviewPage.page, reviewPage.size)
    if (request !== reviewRequest) return
    reviews.value = result.records
    reviewPage.total = result.total
  } catch (error) {
    if (request === reviewRequest) reviewError.value = getErrorMessage(error, '复习历史加载失败')
  } finally {
    if (request === reviewRequest) reviewLoading.value = false
  }
}

function openDetail(row: WrongQuestionItem) {
  if (saving.value) return
  selectedId.value = row.id
  detail.value = null
  reviews.value = []
  saveError.value = ''
  const pending = isStudent.value ? getPendingReview(row.id) : undefined
  Object.assign(draft, {
    note: pending?.note ?? '',
    errorReason: pending?.errorReason ?? '',
    masteryStatus: pending?.masteryStatus ?? row.masteryStatus,
  })
  Object.assign(reviewPage, { page: 1, total: 0 })
  visible.value = true
  void loadDetail(true)
  void loadReviews()
}

function changeReviewPage(value: number) {
  reviewPage.page = value
  void loadReviews()
}

function beforeClose(done: () => void) {
  if (!saving.value) done()
}

async function saveMastery(status: MasteryStatus) {
  if (!isStudent.value || !detail.value || saving.value) return
  saving.value = true
  saveError.value = ''
  try {
    await updateWrongQuestionMastery(detail.value.id, status)
    ElMessage.success('掌握自评已更新')
    await Promise.all([loadDetail(true), loadRows()])
  } catch (error) {
    saveError.value = getErrorMessage(error, '掌握状态更新失败，请重试')
  } finally {
    saving.value = false
  }
}

// Web Crypto randomUUID 仅在安全上下文可用，getRandomValues 兼容 HTTP 局域网开发。
function createRequestId(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

async function saveReview() {
  if (!isStudent.value || !detail.value || saving.value) return
  const note = draft.note.trim()
  const errorReason = draft.errorReason.trim() || null
  const masteryStatus = draft.masteryStatus
  if (!note || note.length > 2000 || (errorReason?.length ?? 0) > 500) {
    saveError.value = '请输入 1–2000 字的复习笔记，错因最多 500 字'
    return
  }
  const id = detail.value.id
  const previous = getPendingReview(id)
  const payload = previous && previous.note === note && previous.errorReason === errorReason && previous.masteryStatus === masteryStatus
    ? previous
    : { requestId: createRequestId(), note, errorReason, masteryStatus }
  setPendingReview(id, payload)
  saving.value = true
  saveError.value = ''
  try {
    await addWrongQuestionReview(id, payload)
    setPendingReview(id)
    draft.note = ''
    draft.errorReason = ''
    reviewPage.page = 1
    ElMessage.success('复习记录已保存')
    await Promise.all([loadDetail(true), loadReviews(), loadRows()])
  } catch (error) {
    saveError.value = getErrorMessage(error, '复习记录保存失败，请重试')
  } finally {
    saving.value = false
  }
}

function displayAnswer(value: WrongQuestionDetail) {
  if (value.questionType === 'TRUE_FALSE') {
    if (value.answerContent === 'true') return '正确'
    if (value.answerContent === 'false') return '错误'
  }
  return formatStudentAnswer(value.answerContent)
}

void loadFilters()
void loadRows()
</script>

<template>
  <div class="wrong-book-page" data-testid="wrong-book-page">
    <el-alert
      :title="isStudent ? '教师批改后，失分题自动进入错题本。你可以记录订正过程并进行掌握自评。' : '查看本租户学生的失分题与复习记录，掌握状态为学生自评。'"
      type="info" :closable="false" show-icon
    />
    <section class="panel">
      <div class="filter-fields">
        <el-input v-model="filters.keyword" maxlength="200" clearable placeholder="题干关键词" aria-label="题干关键词" @keyup.enter="search" @clear="search" />
        <el-select v-if="!isStudent" v-model="filters.studentId" remote filterable clearable placeholder="全部学生（姓名 / 学号）" aria-label="学生筛选" :remote-method="searchStudents" :loading="studentLoading" @visible-change="(opened: boolean) => opened && searchStudents()" @change="search">
          <el-option v-for="student in students" :key="student.id" :value="student.id" :label="`${student.name}（${student.studentNo}）`" />
        </el-select>
        <el-select v-model="filters.subjectId" filterable clearable placeholder="全部科目" aria-label="科目筛选" @change="changeSubject">
          <el-option v-for="subject in subjects" :key="subject.id" :value="subject.id" :label="subject.subjectName" />
        </el-select>
        <el-select v-model="filters.knowledgePointId" filterable clearable :disabled="!filters.subjectId" :loading="pointLoading" :placeholder="filters.subjectId ? '全部知识点' : '请先选科目'" aria-label="知识点筛选" @change="search">
          <el-option v-for="point in points" :key="point.id" :value="point.id" :label="point.label" />
        </el-select>
        <el-select v-model="filters.masteryStatus" clearable placeholder="全部掌握状态" aria-label="掌握状态筛选" @change="search">
          <el-option v-for="option in MASTERY_OPTIONS" :key="option.value" :value="option.value" :label="option.label" />
        </el-select>
        <div class="filter-actions">
          <el-button :icon="Search" type="primary" @click="search">查询</el-button>
          <el-button :icon="RefreshLeft" :disabled="!hasFilters" @click="reset">重置</el-button>
        </div>
      </div>
      <div v-if="filterError" class="error-block" role="alert">
        {{ filterError }} <el-button link type="primary" @click="loadFilters">重试加载选项</el-button>
      </div>
    </section>

    <section class="panel">
      <header class="panel-head">
        <h3>{{ isStudent ? '我的错题' : '学生错题' }} <span class="total-badge">共 {{ page.total }} 题</span></h3>
        <el-button :icon="Refresh" circle :loading="loading" aria-label="刷新错题列表" @click="loadRows" />
      </header>
      <div v-if="listError" class="error-block" role="alert">
        <p>{{ listError }}</p><el-button :icon="Refresh" type="primary" @click="loadRows">重新加载</el-button>
      </div>
      <template v-else>
        <div v-loading="loading" class="question-list" element-loading-text="正在加载错题…">
          <el-empty v-if="!rows.length && !loading" :image-size="88" :description="hasFilters ? '没有符合筛选条件的错题' : '暂无错题'">
            <el-button v-if="hasFilters" @click="reset">清空筛选</el-button>
          </el-empty>
          <article v-for="row in rows" :key="row.id" class="question-row" :data-testid="`wrong-question-${row.id}`">
            <div class="question-summary">
              <div class="meta-line">
                <span v-if="!isStudent">{{ row.studentName || `学生 #${row.studentId}` }}</span>
                <el-tag effect="plain" size="small">{{ row.subjectName || '—' }}</el-tag>
                <span>{{ questionTypeLabel(row.questionType) }}</span>
                <span>来源：{{ row.homeworkTitle }}</span>
              </div>
              <p class="stem-preview">{{ row.stem }}</p>
              <div class="meta-line">
                <span v-for="point in row.knowledgePoints" :key="point.id" class="point-chip">{{ point.pointName }}</span>
                <span>批改时间 {{ formatDateTime(row.gradedAt) }}</span>
              </div>
            </div>
            <div class="row-result">
              <strong class="score">{{ row.score }} / {{ row.fullScore }} 分</strong>
              <el-tag :type="masteryTagType(row.masteryStatus)" size="small">{{ masteryLabel(row.masteryStatus) }}</el-tag>
              <el-button type="primary" link :icon="View" :data-testid="`wrong-question-open-${row.id}`" @click="openDetail(row)">{{ isStudent ? '查看与复习' : '查看详情' }}</el-button>
            </div>
          </article>
        </div>
        <div class="pagination">
          <el-pagination :current-page="page.page" :page-size="page.size" :total="page.total" :page-sizes="[10, 20, 50, 100]" :pager-count="5" :disabled="loading" small background layout="total, sizes, prev, pager, next" @current-change="changePage" @size-change="changeSize" />
        </div>
      </template>
    </section>

    <el-dialog v-model="visible" title="错题详情" width="min(860px, calc(100vw - 24px))" top="4vh" :close-on-click-modal="false" :close-on-press-escape="!saving" :show-close="!saving" :before-close="beforeClose" data-testid="wrong-book-detail-dialog">
      <el-skeleton v-if="detailLoading && !detail" :rows="6" animated />
      <div v-else-if="detailError" class="error-block" role="alert">
        <p>{{ detailError }}</p><el-button type="primary" @click="loadDetail(!detail)">重新加载详情</el-button>
      </div>
      <div v-else-if="detail" class="detail-body">
        <section class="detail-section">
          <div class="meta-line">
            <el-tag effect="plain" size="small">{{ detail.subjectName || '—' }}</el-tag>
            <span>{{ questionTypeLabel(detail.questionType) }}</span>
            <span v-if="!isStudent">学生：{{ detail.studentName || `学生 #${detail.studentId}` }}</span>
            <span>来源：{{ detail.homeworkTitle }}</span>
            <span>批改时间 {{ formatDateTime(detail.gradedAt) }}</span>
          </div>
          <p class="text-block stem">{{ detail.stem }}</p>
          <ul v-if="detail.options.length" class="option-list">
            <li v-for="option in detail.options" :key="option.optionKey">{{ option.optionKey }}. {{ option.optionContent }}</li>
          </ul>
          <div class="meta-line"><span v-for="point in detail.knowledgePoints" :key="point.id" class="point-chip">{{ point.pointName }}</span></div>
        </section>
        <section class="detail-section feedback">
          <h4>原作答与批改反馈</h4>
          <p class="text-block">{{ displayAnswer(detail) }}</p>
          <strong class="score">得分 {{ detail.score }} / {{ detail.fullScore }} 分</strong>
          <h4>教师批注</h4>
          <p class="text-block">{{ detail.comment || '教师未填写批注' }}</p>
        </section>
        <section class="detail-section">
          <div class="section-heading">
            <h4>掌握状态（学生自评） <el-tag :type="masteryTagType(detail.masteryStatus)">{{ masteryLabel(detail.masteryStatus) }}</el-tag></h4>
            <el-button v-if="isStudent" :loading="saving" :disabled="detailLoading" @click="saveMastery(detail.masteryStatus === 'MASTERED' ? 'UNMASTERED' : 'MASTERED')">{{ detail.masteryStatus === 'MASTERED' ? '标记未掌握' : '标记已掌握' }}</el-button>
          </div>
          <template v-if="isStudent">
            <h4>新增复习记录</h4>
            <el-form label-position="top" :disabled="saving || detailLoading">
              <el-form-item label="订正 / 复习笔记" required>
                <el-input v-model="draft.note" type="textarea" :rows="4" maxlength="2000" show-word-limit placeholder="记录订正方法或复习要点" data-testid="wrong-review-note" />
              </el-form-item>
              <el-form-item label="错因（选填）">
                <el-input v-model="draft.errorReason" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="例如：概念混淆、计算错误" data-testid="wrong-review-error-reason" />
              </el-form-item>
              <el-form-item label="复习后的掌握状态">
                <el-radio-group v-model="draft.masteryStatus" data-testid="wrong-review-mastery">
                  <el-radio v-for="option in MASTERY_OPTIONS" :key="option.value" :value="option.value">{{ option.label }}</el-radio>
                </el-radio-group>
              </el-form-item>
              <el-button type="primary" :loading="saving" :disabled="!draft.note.trim() || detailLoading" data-testid="wrong-review-save" @click="saveReview">保存复习记录</el-button>
            </el-form>
            <el-alert v-if="saveError" :title="saveError" type="error" :closable="false" show-icon />
          </template>
        </section>
        <section class="detail-section" data-testid="wrong-review-history">
          <div class="section-heading"><h4>复习历史（{{ reviewPage.total }} 条）</h4><el-button :icon="Refresh" circle :loading="reviewLoading" aria-label="刷新复习历史" @click="loadReviews" /></div>
          <div v-if="reviewError" class="error-block" role="alert"><p>{{ reviewError }}</p><el-button @click="loadReviews">重新加载复习历史</el-button></div>
          <div v-else v-loading="reviewLoading" class="review-list">
            <el-empty v-if="!reviews.length && !reviewLoading" description="暂无复习记录" :image-size="68" />
            <article v-for="review in reviews" :key="review.id" class="review-entry">
              <div class="meta-line"><span>{{ formatDateTime(review.reviewedAt) }}</span><el-tag :type="masteryTagType(review.masteryStatus)" size="small">{{ masteryLabel(review.masteryStatus) }}</el-tag></div>
              <p class="text-block">{{ review.note }}</p>
              <p v-if="review.errorReason" class="text-block muted">错因：{{ review.errorReason }}</p>
            </article>
            <el-pagination v-if="reviewPage.total > reviewPage.size" :current-page="reviewPage.page" :page-size="reviewPage.size" :total="reviewPage.total" :pager-count="5" small background layout="prev, pager, next" @current-change="changeReviewPage" />
          </div>
        </section>
      </div>
      <template #footer><el-button :disabled="saving" @click="visible = false">关闭</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.wrong-book-page, .detail-body { display: flex; flex-direction: column; gap: 16px; min-width: 0; }
.panel { min-width: 0; padding: 20px 22px; background: var(--surface); border: 1px solid var(--line); border-radius: var(--radius-lg); box-shadow: var(--shadow-card); }
.filter-fields { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.filter-fields :deep(.el-input), .filter-fields :deep(.el-select) { width: 190px; }
.filter-actions { display: flex; gap: 8px; flex-wrap: wrap; }
.filter-actions :deep(.el-button + .el-button) { margin-left: 0; }
.panel-head, .section-heading { display: flex; gap: 12px; justify-content: space-between; align-items: center; flex-wrap: wrap; margin-bottom: 12px; }
h3, h4 { margin: 0; color: var(--ink-900); }
h3 { font-size: 16px; }
h4 { font-size: 14px; }
.total-badge, .point-chip { border-radius: 999px; background: var(--brand-50); color: var(--brand-600); font-size: 12px; padding: 2px 9px; font-weight: 500; }
.total-badge { margin-left: 6px; }
.question-list, .review-list { min-height: 100px; }
.question-row { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 16px 4px; border-bottom: 1px solid var(--line); }
.question-summary { flex: 1; min-width: 0; }
.meta-line { display: flex; gap: 6px 12px; flex-wrap: wrap; align-items: center; color: var(--ink-500); font-size: 12px; overflow-wrap: anywhere; }
.stem-preview { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; overflow-wrap: anywhere; color: var(--ink-900); margin: 10px 0; font-weight: 500; }
.row-result { display: flex; flex-shrink: 0; align-items: center; gap: 12px; flex-wrap: wrap; }
.score { color: var(--danger-600); }
.pagination { display: flex; justify-content: flex-end; margin-top: 16px; overflow-x: auto; }
.error-block { color: var(--danger-600); padding: 12px 0; overflow-wrap: anywhere; }
.detail-section { border: 1px solid var(--line); border-radius: var(--radius-md); padding: 16px; min-width: 0; }
.detail-section .el-form { margin-top: 12px; }
.detail-section .el-alert { margin-top: 12px; }
.stem { font-weight: 600; color: var(--ink-900); }
.text-block { margin: 8px 0; white-space: pre-wrap; overflow-wrap: anywhere; }
.option-list { list-style: none; padding: 0; margin: 10px 0; }
.option-list li { padding: 6px 0; white-space: pre-wrap; overflow-wrap: anywhere; }
.feedback { background: var(--canvas); }
.feedback h4:not(:first-child) { margin-top: 12px; }
.review-entry { border-top: 1px solid var(--line); padding: 12px 0; }
.muted { color: var(--ink-500); }
@media (max-width: 720px) {
  .panel { padding: 14px; }
  .filter-fields :deep(.el-input), .filter-fields :deep(.el-select) { width: 100%; }
  .question-row { align-items: flex-start; flex-direction: column; gap: 8px; }
  .question-summary { width: 100%; }
  .row-result { width: 100%; }
  .pagination { justify-content: flex-start; }
  .detail-section { padding: 12px; }
}
</style>
