<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  CircleCheck,
  Clock,
  EditPen,
  InfoFilled,
  Refresh,
  RefreshLeft,
  Search,
  View,
} from '@element-plus/icons-vue'
import {
  fetchMyHomework,
  fetchMyHomeworks,
  submitMyHomework,
} from '@/api/studentHomeworks'
import type {
  StudentHomeworkDetail,
  StudentHomeworkListItem,
  StudentHomeworkQuestion,
  SubmissionStatus,
} from '@/types/api'
import { getErrorMessage } from '@/utils/error'
import { questionTypeLabel } from '@/utils/question'
import {
  SUBMISSION_STATUS_OPTIONS,
  formatDateTime,
  formatDueAt,
  homeworkStatusLabel,
  homeworkStatusTagType,
  submissionStatusLabel,
  submissionStatusTagType,
} from '@/utils/homework'

const PAGE_SIZES = [10, 20, 50, 100]

const filters = reactive<{ status: SubmissionStatus | '' }>({ status: '' })
const pagination = reactive({ page: 1, size: 10, total: 0 })
const rows = ref<StudentHomeworkListItem[]>([])
const loading = ref(false)
const loadError = ref('')

async function loadHomeworks() {
  loading.value = true
  loadError.value = ''
  try {
    const result = await fetchMyHomeworks({
      page: pagination.page,
      size: pagination.size,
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

/* ============================ 作业详情与提交 ============================ */

const detailDialog = reactive<{
  visible: boolean
  loading: boolean
  error: string
  detail: StudentHomeworkDetail | null
}>({
  visible: false,
  loading: false,
  error: '',
  detail: null,
})

const draftAnswers = reactive<Record<number, string>>({})
const submitting = ref(false)
const submitError = ref('')

const detail = computed(() => detailDialog.detail)
const canSubmitDetail = computed(() => {
  const value = detail.value
  if (!value) {
    return false
  }
  if (value.submission.status !== 'PENDING_SUBMIT' || value.status !== 'PUBLISHED') {
    return false
  }
  if (!value.dueAt) {
    return true
  }
  return new Date(value.dueAt).getTime() > Date.now()
})

const answerByQuestion = computed(() => {
  const map = new Map<number, { answerContent: string; score?: number | null; comment?: string | null }>()
  for (const answer of detail.value?.submission.answers ?? []) {
    map.set(answer.questionId, answer)
  }
  return map
})

function resetDraftAnswers(value: StudentHomeworkDetail) {
  for (const key of Object.keys(draftAnswers)) {
    delete draftAnswers[Number(key)]
  }
  for (const question of value.questions) {
    const existing = value.submission.answers.find((item) => item.questionId === question.questionId)
    draftAnswers[question.questionId] = existing?.answerContent ?? ''
  }
}

async function openDetail(row: StudentHomeworkListItem) {
  detailDialog.visible = true
  detailDialog.loading = true
  detailDialog.error = ''
  detailDialog.detail = null
  submitError.value = ''
  try {
    const value = await fetchMyHomework(row.id)
    detailDialog.detail = value
    resetDraftAnswers(value)
  } catch (error) {
    detailDialog.error = getErrorMessage(error, '作业详情加载失败，请稍后重试')
  } finally {
    detailDialog.loading = false
  }
}

function trueFalseOptions() {
  return [
    { optionKey: 'true', optionContent: '正确' },
    { optionKey: 'false', optionContent: '错误' },
  ]
}

function optionsOf(question: StudentHomeworkQuestion) {
  return question.questionType === 'TRUE_FALSE' ? trueFalseOptions() : question.options
}

function multiSelected(question: StudentHomeworkQuestion): string[] {
  const raw = draftAnswers[question.questionId] ?? ''
  return raw
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
}

function setMulti(question: StudentHomeworkQuestion, values: Array<string | number | boolean>) {
  const selected = new Set(values.map(String))
  const ordered = optionsOf(question)
    .map((option) => option.optionKey)
    .filter((key) => selected.has(key))
  draftAnswers[question.questionId] = ordered.join(',')
}

async function handleSubmit() {
  const current = detail.value
  if (!current || submitting.value) {
    return
  }
  submitting.value = true
  submitError.value = ''
  try {
    const updated = await submitMyHomework(current.id, {
      answers: current.questions.map((question) => ({
        questionId: question.questionId,
        answerContent: draftAnswers[question.questionId] ?? '',
      })),
    })
    detailDialog.detail = updated
    resetDraftAnswers(updated)
    ElMessage.success('作业已提交，等待教师批改')
    await loadHomeworks()
  } catch (error) {
    submitError.value = getErrorMessage(error, '作业提交失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

function detailHint(value: StudentHomeworkDetail): string {
  if (value.submission.status === 'GRADED') {
    return '教师已完成人工批改，以下为你的作答与批改结果。'
  }
  if (value.submission.status === 'PENDING_GRADE') {
    return '作业已提交，等待教师人工批改；批改完成前不显示得分。'
  }
  if (value.status === 'CLOSED') {
    return '作业已关闭，无法继续提交。'
  }
  if (value.dueAt && new Date(value.dueAt).getTime() <= Date.now()) {
    return '作业已超过截止时间，无法提交。'
  }
  return '请完成全部题目后一次性提交；未填写的题目按未作答保存，提交后不可修改。'
}

void loadHomeworks()
</script>

<template>
  <div class="student-homework-page" data-testid="student-homework-page">
    <section class="ai-hint">
      <el-icon class="ai-hint-icon"><InfoFilled /></el-icon>
      <div class="ai-hint-text">
        <strong>我的作业</strong>
        <span>
          查看老师布置的作业并在线提交作答；批改由教师人工完成，本页不会展示参考答案、解析或评分标准。AI 辅助批改将在第三阶段接入。
        </span>
      </div>
    </section>

    <section class="panel filter-panel">
      <div class="filter-bar">
        <div class="filter-fields">
          <el-select
            v-model="filters.status"
            class="filter-select"
            placeholder="全部提交状态"
            clearable
            value-on-clear=""
            aria-label="提交状态筛选"
            data-testid="student-homework-status-filter"
            @change="handleSearch"
          >
            <el-option
              v-for="option in SUBMISSION_STATUS_OPTIONS"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
          <el-button type="primary" :icon="Search" data-testid="student-homework-search-btn" @click="handleSearch">
            查询
          </el-button>
          <el-button
            :icon="RefreshLeft"
            :disabled="!filters.status"
            data-testid="student-homework-reset-btn"
            @click="handleReset"
          >
            重置
          </el-button>
        </div>
      </div>
    </section>

    <section class="panel table-panel">
      <header class="panel-head">
        <div>
          <h3>
            作业列表
            <span v-if="pagination.total > 0" class="total-badge">共 {{ pagination.total }} 份</span>
          </h3>
          <p>数据来自后端 /api/student/homeworks（按当前登录账号关联的学生档案返回本人作业）</p>
        </div>
        <el-button
          :icon="Refresh"
          circle
          :loading="loading"
          aria-label="刷新作业列表"
          title="刷新"
          data-testid="student-homework-refresh-btn"
          @click="loadHomeworks"
        />
      </header>

      <div v-if="loadError" class="state-block error-state" role="alert">
        <strong>作业列表加载失败</strong>
        <p>{{ loadError }}</p>
        <el-button type="primary" :icon="Refresh" @click="loadHomeworks">重新加载</el-button>
      </div>

      <template v-else>
        <div class="table-scroll">
          <el-table
            v-loading="loading"
            :data="rows"
            class="homework-table"
            row-key="id"
            element-loading-text="正在加载我的作业…"
            data-testid="student-homework-table"
          >
            <el-table-column label="作业编码与标题" min-width="240" fixed="left">
              <template #default="{ row }">
                <div class="title-cell">
                  <span class="homework-code">{{ row.homeworkCode }}</span>
                  <span class="homework-title">{{ row.title }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="科目" width="100">
              <template #default="{ row }">{{ row.subjectName || '—' }}</template>
            </el-table-column>
            <el-table-column label="作业状态" width="96">
              <template #default="{ row }">
                <el-tag size="small" :type="homeworkStatusTagType(row.status)" effect="light">
                  {{ homeworkStatusLabel(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="题量与满分" width="120">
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
            <el-table-column label="我的提交" width="210">
              <template #default="{ row }">
                <div class="submission-cell">
                  <el-tag
                    size="small"
                    :type="submissionStatusTagType(row.submissionStatus)"
                    effect="light"
                  >
                    {{ submissionStatusLabel(row.submissionStatus) }}
                  </el-tag>
                  <span v-if="row.submissionStatus === 'GRADED'" class="score-text">
                    得分 {{ row.myScore ?? 0 }} / {{ row.totalScore }}
                  </span>
                  <span v-else-if="row.submissionStatus === 'PENDING_SUBMIT' && row.canSubmit" class="muted">
                    请在截止前提交
                  </span>
                  <span v-else-if="row.submissionStatus === 'PENDING_SUBMIT'" class="muted">
                    已截止 / 已关闭
                  </span>
                  <span v-else class="muted">已提交 {{ formatDateTime(row.submittedAt) }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="128" fixed="right">
              <template #default="{ row }">
                <el-button
                  link
                  type="primary"
                  :icon="row.canSubmit ? EditPen : View"
                  :data-testid="`student-homework-open-${row.id}`"
                  @click="openDetail(row)"
                >
                  {{ row.canSubmit ? '查看并作答' : '查看' }}
                </el-button>
              </template>
            </el-table-column>
            <template #empty>
              <div class="empty-state">
                <el-empty
                  :image-size="88"
                  :description="
                    filters.status
                      ? '没有符合筛选条件的作业，试试调整提交状态'
                      : '暂无已分配作业，请等待老师发布作业'
                  "
                >
                  <el-button v-if="filters.status" @click="handleReset">清空筛选</el-button>
                </el-empty>
              </div>
            </template>
          </el-table>
        </div>

        <div class="table-footnote">
          <span>提交状态：待提交 → 待批改 → 已批改；提交后不可修改，批改结果由教师人工给出</span>
          <el-pagination
            v-model:current-page="pagination.page"
            v-model:page-size="pagination.size"
            :total="pagination.total"
            :page-sizes="PAGE_SIZES"
            :disabled="loading"
            layout="total, sizes, prev, pager, next"
            background
            small
            data-testid="student-homework-pagination"
            @current-change="handlePageChange"
            @size-change="handleSizeChange"
          />
        </div>
      </template>
    </section>

    <el-dialog
      v-model="detailDialog.visible"
      title="作业详情"
      width="min(920px, calc(100vw - 24px))"
      top="4vh"
      :close-on-click-modal="false"
      class="homework-dialog"
      data-testid="student-homework-detail-dialog"
    >
      <div v-if="detailDialog.loading" class="dialog-loading">
        <el-skeleton :rows="6" animated />
      </div>
      <div v-else-if="detailDialog.error" class="state-block error-state" role="alert">
        <strong>作业详情加载失败</strong>
        <p>{{ detailDialog.error }}</p>
      </div>
      <div v-else-if="detail" class="detail-body">
        <header class="detail-head">
          <div class="detail-title-line">
            <h3>{{ detail.title }}</h3>
            <el-tag size="small" :type="homeworkStatusTagType(detail.status)" effect="light">
              {{ homeworkStatusLabel(detail.status) }}
            </el-tag>
            <el-tag
              size="small"
              :type="submissionStatusTagType(detail.submission.status)"
              effect="light"
            >
              {{ submissionStatusLabel(detail.submission.status) }}
            </el-tag>
          </div>
          <p class="detail-sub">
            <span class="homework-code">{{ detail.homeworkCode }}</span>
            <span>科目：{{ detail.subjectName || '—' }}</span>
            <span>截止：{{ formatDueAt(detail.dueAt) }}</span>
            <span>满分：{{ detail.totalScore }} 分</span>
          </p>
          <p v-if="detail.description" class="detail-desc">{{ detail.description }}</p>
        </header>

        <el-alert :title="detailHint(detail)" type="info" :closable="false" show-icon />

        <div v-if="detail.submission.status === 'GRADED'" class="result-banner" data-testid="student-homework-result">
          <div class="result-score">
            <span>我的得分</span>
            <strong>{{ detail.submission.myScore ?? 0 }} / {{ detail.totalScore }} 分</strong>
          </div>
          <div class="result-comment">
            <span>教师总评</span>
            <p>{{ detail.submission.teacherComment || '教师未填写总评' }}</p>
          </div>
          <div class="result-time">
            <el-icon><Clock /></el-icon>
            <span>批改时间：{{ formatDateTime(detail.submission.gradedAt) }}</span>
          </div>
        </div>

        <div v-if="submitError" role="alert">
          <el-alert :title="submitError" type="error" :closable="false" show-icon />
        </div>

        <div class="question-list">
          <article
            v-for="(question, index) in detail.questions"
            :key="question.questionId"
            class="question-card"
            :data-testid="`student-homework-question-${question.questionId}`"
          >
            <header class="question-head">
              <span class="question-index">{{ index + 1 }}</span>
              <strong>{{ question.questionCode || `题目 #${question.questionId}` }}</strong>
              <el-tag size="small" effect="light" type="primary">
                {{ questionTypeLabel(question.questionType) }}
              </el-tag>
              <span class="score-chip">{{ question.score }} 分</span>
            </header>
            <p class="question-stem">{{ question.stem || '—' }}</p>
            <div v-if="question.knowledgePoints.length" class="point-list">
              <span v-for="point in question.knowledgePoints" :key="point.id" class="point-chip">
                {{ point.pointName }}
              </span>
            </div>

            <!-- 待提交：作答区域 -->
            <template v-if="detail.submission.status === 'PENDING_SUBMIT'">
              <div v-if="canSubmitDetail" class="answer-area">
                <template v-if="question.questionType === 'SINGLE_CHOICE' || question.questionType === 'TRUE_FALSE'">
                  <el-radio-group
                    v-model="draftAnswers[question.questionId]"
                    class="choice-group"
                    :data-testid="`student-answer-${question.questionId}`"
                  >
                    <el-radio
                      v-for="option in optionsOf(question)"
                      :key="option.optionKey"
                      :value="option.optionKey"
                      class="choice-option"
                    >
                      {{ option.optionKey }}. {{ option.optionContent }}
                    </el-radio>
                  </el-radio-group>
                </template>
                <template v-else-if="question.questionType === 'MULTIPLE_CHOICE'">
                  <el-checkbox-group
                    :model-value="multiSelected(question)"
                    class="choice-group"
                    :data-testid="`student-answer-${question.questionId}`"
                    @update:model-value="(value: Array<string | number | boolean>) => setMulti(question, value)"
                  >
                    <el-checkbox
                      v-for="option in question.options"
                      :key="option.optionKey"
                      :value="option.optionKey"
                      class="choice-option"
                    >
                      {{ option.optionKey }}. {{ option.optionContent }}
                    </el-checkbox>
                  </el-checkbox-group>
                </template>
                <template v-else>
                  <el-input
                    v-model="draftAnswers[question.questionId]"
                    type="textarea"
                    :autosize="{ minRows: 2, maxRows: 8 }"
                    maxlength="20000"
                    :placeholder="
                      question.questionType === 'FILL_BLANK'
                        ? '请填写答案；多个空可按顺序用分号分隔'
                        : '请写出你的解答过程与答案'
                    "
                    :data-testid="`student-answer-${question.questionId}`"
                  />
                </template>
              </div>
              <p v-else class="readonly-note">
                {{ detail.status === 'CLOSED' ? '作业已关闭，未提交的作答无法保存。' : '作业已超过截止时间，无法提交。' }}
              </p>
            </template>

            <!-- 已提交：展示本人作答与批改结果 -->
            <template v-else>
              <div class="my-answer-box">
                <span class="answer-label">我的作答</span>
                <div class="my-answer-text">
                  {{ answerByQuestion.get(question.questionId)?.answerContent?.trim() || '（未作答）' }}
                </div>
              </div>
              <div
                v-if="detail.submission.status === 'GRADED'"
                class="grade-box"
                :data-testid="`student-grade-${question.questionId}`"
              >
                <div class="grade-line">
                  <span class="answer-label">本题得分</span>
                  <strong>{{ answerByQuestion.get(question.questionId)?.score ?? 0 }} / {{ question.score }} 分</strong>
                </div>
                <div v-if="answerByQuestion.get(question.questionId)?.comment" class="grade-line">
                  <span class="answer-label">教师批注</span>
                  <span>{{ answerByQuestion.get(question.questionId)?.comment }}</span>
                </div>
              </div>
            </template>
          </article>
        </div>
      </div>

      <template #footer>
        <div class="dialog-footer">
          <span class="footer-note">
            <template v-if="detail?.submission.status === 'GRADED'">
              <el-icon><CircleCheck /></el-icon>
              批改结果由教师人工评定
            </template>
            <template v-else-if="detail?.submission.status === 'PENDING_GRADE'">
              已提交，等待教师人工批改
            </template>
            <template v-else>
              <template v-if="canSubmitDetail">提交后将立即锁定作答，请确认无误后再提交</template>
            </template>
          </span>
          <div class="footer-actions">
            <el-button :disabled="submitting" @click="detailDialog.visible = false">
              {{ canSubmitDetail ? '稍后作答' : '关闭' }}
            </el-button>
            <el-button
              v-if="canSubmitDetail"
              type="primary"
              :loading="submitting"
              data-testid="student-homework-submit-btn"
              @click="handleSubmit"
            >
              提交作业
            </el-button>
          </div>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.student-homework-page {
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

.filter-panel {
  padding: 16px 20px;
}

.filter-fields {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
}

.filter-fields :deep(.el-button + .el-button) {
  margin-left: 0;
}

.filter-select {
  width: 180px;
}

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
  min-width: 1020px;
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

.submission-cell {
  display: flex;
  flex-direction: column;
  gap: 5px;
  align-items: flex-start;
}

.score-text {
  color: var(--brand-600);
  font-size: 12.5px;
  font-weight: 700;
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

.error-state p {
  color: var(--danger-600);
}

.dialog-loading {
  padding: 14px 4px;
}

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
  padding: 10px 12px;
  margin: 8px 0 0;
  color: var(--ink-700);
  font-size: 12.5px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
  background: #f8f9fc;
  border-radius: 10px;
}

.result-banner {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 24px;
  align-items: center;
  padding: 14px 16px;
  background: linear-gradient(90deg, #ecfdf5 0%, #f6fffb 100%);
  border: 1px solid #a7f3d0;
  border-radius: 13px;
}

.result-score,
.result-comment {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.result-score span,
.result-comment span {
  color: var(--ink-500);
  font-size: 11.5px;
}

.result-score strong {
  color: #047857;
  font-size: 18px;
  font-weight: 700;
}

.result-comment {
  flex: 1;
  min-width: 180px;
}

.result-comment p {
  margin: 0;
  color: var(--ink-900);
  font-size: 13px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

.result-time {
  display: flex;
  gap: 5px;
  align-items: center;
  color: var(--ink-400);
  font-size: 12px;
}

.question-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.question-card {
  padding: 14px;
  background: #ffffff;
  border: 1px solid #e8ecf5;
  border-radius: 13px;
}

.question-head {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
  align-items: center;
  margin-bottom: 8px;
  color: var(--ink-900);
  font-size: 13px;
}

.question-index {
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

.score-chip {
  padding: 2px 8px;
  margin-left: auto;
  color: #92400e;
  font-size: 11.5px;
  font-weight: 600;
  white-space: nowrap;
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 999px;
}

.question-stem {
  margin: 0 0 8px;
  color: var(--ink-900);
  font-size: 13.5px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

.point-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 10px;
}

.point-chip {
  padding: 2px 8px;
  color: var(--ink-500);
  font-size: 11.5px;
  background: #f4f6fb;
  border-radius: 999px;
}

.answer-area {
  padding: 12px;
  background: #fbfcfe;
  border: 1px solid #e8ecf5;
  border-radius: 11px;
}

.choice-group {
  display: flex;
  flex-direction: column;
  gap: 6px;
  align-items: flex-start;
}

.choice-option {
  height: auto;
  padding: 6px 10px;
  margin-right: 0;
  white-space: normal;
  border-radius: 9px;
}

.choice-option:hover {
  background: var(--brand-50);
}

.readonly-note {
  padding: 10px 12px;
  margin: 0;
  color: #92400e;
  font-size: 12.5px;
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 10px;
}

.my-answer-box {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  padding: 10px 12px;
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 10px;
}

.answer-label {
  flex-shrink: 0;
  min-width: 62px;
  color: var(--brand-600);
  font-size: 11.5px;
  font-weight: 600;
}

.my-answer-text {
  flex: 1;
  min-width: 0;
  color: var(--ink-900);
  font-size: 13px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}

.grade-box {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px 12px;
  margin-top: 8px;
  color: var(--ink-700);
  font-size: 12.5px;
  line-height: 1.65;
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
  border-radius: 10px;
}

.grade-line {
  display: flex;
  gap: 8px;
  align-items: flex-start;
}

.grade-line strong {
  color: #047857;
  font-size: 13px;
}

.dialog-footer {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
}

.footer-note {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  color: var(--ink-400);
  font-size: 12px;
}

.footer-actions {
  display: flex;
  gap: 8px;
  margin-left: auto;
}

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

@media (max-width: 720px) {
  .panel {
    padding: 14px;
    border-radius: 16px;
  }

  .filter-select {
    width: 100%;
  }

  .filter-fields {
    display: grid;
    grid-template-columns: 1fr;
    gap: 8px;
  }

  .table-footnote {
    flex-direction: column;
    align-items: flex-start;
  }

  .question-head .score-chip {
    margin-left: 0;
  }

  .my-answer-box {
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
