<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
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
} from '@element-plus/icons-vue'
import { fetchSubjectOptions } from '@/api/subjects'
import { fetchKnowledgePointTree } from '@/api/knowledgePoints'
import {
  archiveQuestion,
  createQuestion,
  deleteQuestion,
  fetchQuestion,
  fetchQuestionVersion,
  fetchQuestionVersions,
  fetchQuestions,
  publishQuestion,
  updateQuestion,
} from '@/api/questions'
import type {
  KnowledgePointNode,
  QuestionCreatePayload,
  QuestionDetail,
  QuestionListItem,
  QuestionStatus,
  QuestionType,
  QuestionUpdatePayload,
  QuestionVersionSummary,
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
import {
  QUESTION_STATUS_OPTIONS,
  QUESTION_TYPE_OPTIONS,
  formatAnswerSummary,
  isChoiceType,
  questionStatusLabel,
  questionStatusTagType,
  questionTypeLabel,
  scoringPointsOf,
} from '@/utils/question'

const router = useRouter()

const OPTION_KEYS = ['A', 'B', 'C', 'D', 'E', 'F', 'G', 'H']
const PAGE_SIZES = [10, 20, 50, 100]

interface TreeOption {
  value: number
  label: string
  children: TreeOption[]
}

function toTreeOptions(nodes: KnowledgePointNode[]): TreeOption[] {
  return nodes.map((node) => ({
    value: node.id,
    label: `${node.pointName}（${node.pointCode}）`,
    children: toTreeOptions(node.children ?? []),
  }))
}

function formatDateTime(value?: string | null): string {
  if (!value) {
    return '—'
  }
  return value.replace('T', ' ').slice(0, 16)
}

function extractStringArray(value: unknown): string[] {
  return Array.isArray(value)
    ? value.filter((item): item is string => typeof item === 'string')
    : []
}

function extractStringMatrix(value: unknown): string[][] {
  return Array.isArray(value)
    ? value
        .filter((item): item is unknown[] => Array.isArray(item))
        .map((row) => extractStringArray(row))
    : []
}

/* ============================ 科目与筛选项 ============================ */

const subjects = ref<Subject[]>([])
const subjectLoading = ref(false)
const subjectError = ref('')

const filters = reactive<{
  keyword: string
  subjectId: number | null
  questionType: QuestionType | ''
  difficulty: number | ''
  grade: number | ''
  status: QuestionStatus | ''
  knowledgePointId: number | null
}>({
  keyword: '',
  subjectId: null,
  questionType: '',
  difficulty: '',
  grade: '',
  status: '',
  knowledgePointId: null,
})

const pagination = reactive({
  page: 1,
  size: 10,
  total: 0,
})

const rows = ref<QuestionListItem[]>([])
const loading = ref(false)
const loadError = ref('')

const filterTree = ref<KnowledgePointNode[]>([])
const filterTreeLoading = ref(false)
const filterTreeOptions = computed(() => toTreeOptions(filterTree.value))

const selectedFilterSubject = computed(
  () => subjects.value.find((item) => item.id === filters.subjectId) ?? null,
)

const filterGradeOptions = computed(() => {
  const subject = selectedFilterSubject.value
  if (!subject) {
    return GRADE_OPTIONS
  }
  return GRADE_OPTIONS.filter(
    (grade) => grade.value >= subject.gradeMin && grade.value <= subject.gradeMax,
  )
})

const hasActiveFilters = computed(
  () =>
    filters.keyword.trim() !== '' ||
    filters.subjectId !== null ||
    filters.questionType !== '' ||
    filters.difficulty !== '' ||
    filters.grade !== '' ||
    filters.status !== '' ||
    filters.knowledgePointId !== null,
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

async function loadFilterTree() {
  const subjectId = typeof filters.subjectId === 'number' ? filters.subjectId : null
  if (subjectId === null) {
    filterTree.value = []
    filters.knowledgePointId = null
    return
  }
  filterTreeLoading.value = true
  try {
    filterTree.value = await fetchKnowledgePointTree({ subjectId })
  } catch {
    filterTree.value = []
  } finally {
    filterTreeLoading.value = false
  }
}

async function loadQuestions() {
  loading.value = true
  loadError.value = ''
  try {
    const result = await fetchQuestions({
      page: pagination.page,
      size: pagination.size,
      keyword: filters.keyword.trim() || undefined,
      subjectId: typeof filters.subjectId === 'number' ? filters.subjectId : undefined,
      questionType: filters.questionType || undefined,
      difficulty: typeof filters.difficulty === 'number' ? filters.difficulty : undefined,
      grade: typeof filters.grade === 'number' ? filters.grade : undefined,
      status: filters.status || undefined,
      knowledgePointId:
        typeof filters.knowledgePointId === 'number' ? filters.knowledgePointId : undefined,
    })
    rows.value = result.records
    pagination.total = result.total
    // 当前页因删除/筛选变空时回退一页
    if (!result.records.length && result.total > 0 && pagination.page > 1) {
      pagination.page = Math.max(1, Math.ceil(result.total / pagination.size))
      loading.value = false
      await loadQuestions()
      return
    }
  } catch (error) {
    rows.value = []
    pagination.total = 0
    loadError.value = getErrorMessage(error, '加载题库列表失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pagination.page = 1
  void loadQuestions()
}

function handleReset() {
  filters.keyword = ''
  filters.subjectId = null
  filters.questionType = ''
  filters.difficulty = ''
  filters.grade = ''
  filters.status = ''
  filters.knowledgePointId = null
  filterTree.value = []
  pagination.page = 1
  void loadQuestions()
}

function handleSubjectChange() {
  filters.knowledgePointId = null
  if (typeof filters.grade === 'number' && selectedFilterSubject.value) {
    const subject = selectedFilterSubject.value
    if (filters.grade < subject.gradeMin || filters.grade > subject.gradeMax) {
      filters.grade = ''
    }
  }
  if (typeof filters.subjectId === 'number') {
    void loadFilterTree()
  } else {
    filterTree.value = []
  }
  handleSearch()
}

function handlePageChange(page: number) {
  pagination.page = page
  void loadQuestions()
}

function handleSizeChange(size: number) {
  pagination.size = size
  pagination.page = 1
  void loadQuestions()
}

async function reloadAll() {
  await loadSubjects()
  await loadQuestions()
}

/* ============================ 新建 / 编辑表单 ============================ */

interface OptionFormRow {
  optionKey: string
  optionContent: string
}

interface QuestionForm {
  subjectId: number | null
  questionCode: string
  questionType: QuestionType
  stem: string
  difficulty: number
  gradeMin: number | null
  gradeMax: number | null
  knowledgePointIds: number[]
  options: OptionFormRow[]
  correctSingleIndex: number | null
  correctMultipleIndexes: number[]
  trueFalseValue: boolean
  blanks: string[][]
  scoringPoints: string[]
  referenceAnswer: string
  explanation: string
  scoringRubric: string
}

const formDialog = reactive<{
  visible: boolean
  mode: 'create' | 'edit'
  questionId: number | null
  editDetail: QuestionDetail | null
}>({
  visible: false,
  mode: 'create',
  questionId: null,
  editDetail: null,
})

const formRef = ref<FormInstance>()
const submitting = ref(false)
const submitError = ref('')
const formKnowledgeTree = ref<KnowledgePointNode[]>([])
const formKnowledgeLoading = ref(false)
const formKnowledgeOptions = computed(() => toTreeOptions(formKnowledgeTree.value))

function createEmptyForm(): QuestionForm {
  return {
    subjectId: null,
    questionCode: '',
    questionType: 'SINGLE_CHOICE',
    stem: '',
    difficulty: 2,
    gradeMin: null,
    gradeMax: null,
    knowledgePointIds: [],
    options: [
      { optionKey: 'A', optionContent: '' },
      { optionKey: 'B', optionContent: '' },
      { optionKey: 'C', optionContent: '' },
      { optionKey: 'D', optionContent: '' },
    ],
    correctSingleIndex: null,
    correctMultipleIndexes: [],
    trueFalseValue: true,
    blanks: [[]],
    scoringPoints: [''],
    referenceAnswer: '',
    explanation: '',
    scoringRubric: '',
  }
}

const form = reactive<QuestionForm>(createEmptyForm())

const formSubject = computed(
  () => subjects.value.find((item) => item.id === form.subjectId) ?? null,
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

const optionKeyOptions = computed(() => {
  const keys = new Set(OPTION_KEYS)
  for (const option of form.options) {
    if (option.optionKey) {
      keys.add(option.optionKey)
    }
  }
  return Array.from(keys)
})

const isEditMode = computed(() => formDialog.mode === 'edit')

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

function validateKnowledgePoints(
  _rule: unknown,
  _value: unknown,
  callback: (error?: string | Error) => void,
) {
  if (!form.knowledgePointIds.length) {
    callback(new Error('请至少关联一个知识点'))
    return
  }
  callback()
}

const rules: FormRules<QuestionForm> = {
  subjectId: [{ required: true, message: '请选择所属科目', trigger: 'change' }],
  questionCode: [
    { required: true, whitespace: true, message: '请输入题目编码', trigger: 'blur' },
    { max: 64, message: '题目编码长度不能超过 64 个字符', trigger: ['blur', 'change'] },
    {
      pattern: /^[A-Za-z0-9_.-]+$/,
      message: '题目编码只能包含字母、数字、下划线、短横线和点',
      trigger: ['blur', 'change'],
    },
  ],
  questionType: [{ required: true, message: '请选择题型', trigger: 'change' }],
  stem: [
    { required: true, whitespace: true, message: '请输入题干', trigger: 'blur' },
    { max: 20000, message: '题干长度不能超过 20000 个字符', trigger: ['blur', 'change'] },
  ],
  gradeMin: [{ validator: validateGradeMin, trigger: 'change' }],
  gradeMax: [{ validator: validateGradeMax, trigger: 'change' }],
  knowledgePointIds: [{ validator: validateKnowledgePoints, trigger: 'change' }],
}

async function loadFormKnowledgeTree(subjectId: number | null) {
  if (subjectId === null) {
    formKnowledgeTree.value = []
    return
  }
  formKnowledgeLoading.value = true
  try {
    formKnowledgeTree.value = await fetchKnowledgePointTree({ subjectId })
  } catch (error) {
    formKnowledgeTree.value = []
    ElMessage.error(getErrorMessage(error, '加载该科目知识点失败'))
  } finally {
    formKnowledgeLoading.value = false
  }
}

function handleFormSubjectChange() {
  form.knowledgePointIds = []
  const subject = formSubject.value
  if (subject) {
    form.gradeMin = subject.gradeMin
    form.gradeMax = subject.gradeMax
  }
  void loadFormKnowledgeTree(form.subjectId)
}

function handleFormTypeChange(type: QuestionType) {
  form.correctSingleIndex = null
  form.correctMultipleIndexes = []
  form.trueFalseValue = true
  form.blanks = [[]]
  form.scoringPoints = ['']
  form.referenceAnswer = ''
  if (isChoiceType(type) && !form.options.length) {
    form.options = [
      { optionKey: 'A', optionContent: '' },
      { optionKey: 'B', optionContent: '' },
      { optionKey: 'C', optionContent: '' },
      { optionKey: 'D', optionContent: '' },
    ]
  }
  if (!isChoiceType(type)) {
    form.options = []
  }
}

function addOption() {
  if (form.options.length >= OPTION_KEYS.length) {
    return
  }
  const used = new Set(form.options.map((item) => item.optionKey))
  const nextKey = OPTION_KEYS.find((key) => !used.has(key))
  if (!nextKey) {
    return
  }
  form.options.push({ optionKey: nextKey, optionContent: '' })
}

function removeOption(index: number) {
  if (form.options.length <= 1) {
    return
  }
  form.options.splice(index, 1)
  if (form.correctSingleIndex === index) {
    form.correctSingleIndex = null
  } else if (form.correctSingleIndex !== null && form.correctSingleIndex > index) {
    form.correctSingleIndex -= 1
  }
  form.correctMultipleIndexes = form.correctMultipleIndexes
    .filter((item) => item !== index)
    .map((item) => (item > index ? item - 1 : item))
}

function addBlank() {
  form.blanks.push([])
}

function removeBlank(index: number) {
  if (form.blanks.length <= 1) {
    return
  }
  form.blanks.splice(index, 1)
}

function addScoringPoint() {
  form.scoringPoints.push('')
}

function removeScoringPoint(index: number) {
  if (form.scoringPoints.length <= 1) {
    form.scoringPoints[index] = ''
    return
  }
  form.scoringPoints.splice(index, 1)
}

function openCreate() {
  if (!subjects.value.length) {
    return
  }
  const preferred =
    subjects.value.find((item) => item.id === filters.subjectId) ?? subjects.value[0]
  Object.assign(form, createEmptyForm())
  form.subjectId = preferred.id
  form.gradeMin = preferred.gradeMin
  form.gradeMax = preferred.gradeMax
  Object.assign(formDialog, {
    visible: true,
    mode: 'create',
    questionId: null,
    editDetail: null,
  })
  submitError.value = ''
  void loadFormKnowledgeTree(preferred.id)
  void formRef.value?.clearValidate()
}

function populateFormFromDetail(detail: QuestionDetail) {
  Object.assign(form, createEmptyForm())
  form.subjectId = detail.subjectId
  form.questionCode = detail.questionCode
  form.questionType = detail.questionType
  form.stem = detail.stem
  form.difficulty = detail.difficulty ?? 2
  form.gradeMin = detail.gradeMin
  form.gradeMax = detail.gradeMax
  form.knowledgePointIds = [...detail.knowledgePointIds]
  const answerData = detail.answer?.answerData ?? {}
  if (isChoiceType(detail.questionType)) {
    const sortedOptions = [...detail.options].sort(
      (a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0),
    )
    form.options = sortedOptions.map((option) => ({
      optionKey: option.optionKey,
      optionContent: option.optionContent,
    }))
    const correctKeys = extractStringArray(answerData.correctOptionKeys)
    if (detail.questionType === 'SINGLE_CHOICE') {
      form.correctSingleIndex = form.options.findIndex((option) =>
        correctKeys.includes(option.optionKey),
      )
      if (form.correctSingleIndex < 0) {
        form.correctSingleIndex = null
      }
    } else {
      form.correctMultipleIndexes = form.options
        .map((option, index) => (correctKeys.includes(option.optionKey) ? index : -1))
        .filter((index) => index >= 0)
    }
  } else {
    form.options = []
  }
  if (typeof answerData.value === 'boolean') {
    form.trueFalseValue = answerData.value
  }
  const blanks = extractStringMatrix(answerData.blanks)
  if (blanks.length) {
    form.blanks = blanks.map((row) => [...row])
  }
  const points = extractStringArray(answerData.scoringPoints)
  if (points.length) {
    form.scoringPoints = [...points]
  }
  form.referenceAnswer = detail.answer?.referenceAnswer ?? ''
  form.explanation = detail.answer?.explanation ?? ''
  form.scoringRubric = detail.answer?.scoringRubric ?? ''
}

const editingId = ref<number | null>(null)

async function openEdit(row: QuestionListItem) {
  if (editingId.value !== null) {
    return
  }
  editingId.value = row.id
  try {
    const detail = await fetchQuestion(row.id)
    populateFormFromDetail(detail)
    Object.assign(formDialog, {
      visible: true,
      mode: 'edit',
      questionId: row.id,
      editDetail: detail,
    })
    submitError.value = ''
    void loadFormKnowledgeTree(detail.subjectId)
    void formRef.value?.clearValidate()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '加载题目详情失败，请稍后重试'))
  } finally {
    editingId.value = null
  }
}

function buildAnswerData(): Record<string, unknown> {
  switch (form.questionType) {
    case 'SINGLE_CHOICE': {
      const selected =
        form.correctSingleIndex === null ? null : form.options[form.correctSingleIndex]
      return { correctOptionKeys: selected ? [selected.optionKey] : [] }
    }
    case 'MULTIPLE_CHOICE': {
      const keys = form.options
        .filter((_, index) => form.correctMultipleIndexes.includes(index))
        .map((option) => option.optionKey)
      return { correctOptionKeys: keys }
    }
    case 'TRUE_FALSE':
      return { value: form.trueFalseValue }
    case 'FILL_BLANK':
      return {
        blanks: form.blanks.map((blank) =>
          blank.map((item) => item.trim()).filter(Boolean),
        ),
      }
    case 'SHORT_ANSWER':
      return {
        scoringPoints: form.scoringPoints
          .map((item) => item.trim())
          .filter(Boolean),
      }
    default:
      return {}
  }
}

function validateBeforeSubmit(): string {
  if (!isChoiceType(form.questionType)) {
    if (form.questionType === 'FILL_BLANK') {
      if (!form.blanks.length) {
        return '填空题至少需要一个空'
      }
      if (form.blanks.some((blank) => !blank.some((item) => item.trim()))) {
        return '每个空至少提供一个可接受答案'
      }
    }
    if (form.questionType === 'SHORT_ANSWER' && !form.referenceAnswer.trim()) {
      return '解答题必须填写参考答案'
    }
    return ''
  }
  if (form.options.length < 2 || form.options.length > 8) {
    return '选择题选项数量必须为 2-8 个'
  }
  const keys = form.options.map((option) => option.optionKey.trim())
  if (new Set(keys).size !== keys.length) {
    return '选项 key 不能重复'
  }
  if (form.options.some((option) => !option.optionContent.trim())) {
    return '选项内容不能为空'
  }
  if (form.questionType === 'SINGLE_CHOICE') {
    if (form.correctSingleIndex === null) {
      return '正确答案数量不正确：单选题必须有且仅有 1 个正确选项'
    }
  }
  if (form.questionType === 'MULTIPLE_CHOICE' && form.correctMultipleIndexes.length < 2) {
    return '正确答案数量不正确：多选题至少需要 2 个正确选项'
  }
  return ''
}

async function handleSubmit() {
  if (submitting.value || !formRef.value) {
    return
  }
  submitError.value = ''
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  const localError = validateBeforeSubmit()
  if (localError) {
    submitError.value = localError
    return
  }
  if (form.subjectId === null || form.gradeMin === null || form.gradeMax === null) {
    return
  }
  const options = isChoiceType(form.questionType)
    ? form.options.map((option, index) => ({
        optionKey: option.optionKey.trim(),
        optionContent: option.optionContent.trim(),
        sortOrder: (index + 1) * 10,
      }))
    : []
  const answer = {
    answerData: buildAnswerData(),
    referenceAnswer: form.referenceAnswer.trim() || null,
    explanation: form.explanation.trim() || null,
    scoringRubric:
      form.questionType === 'SHORT_ANSWER' ? form.scoringRubric.trim() || null : null,
  }
  const common = {
    stem: form.stem.trim(),
    difficulty: form.difficulty,
    gradeMin: form.gradeMin,
    gradeMax: form.gradeMax,
    knowledgePointIds: [...form.knowledgePointIds],
    options,
    answer,
  }
  submitting.value = true
  try {
    if (formDialog.mode === 'create') {
      const payload: QuestionCreatePayload = {
        subjectId: form.subjectId,
        questionCode: form.questionCode.trim(),
        questionType: form.questionType,
        ...common,
      }
      await createQuestion(payload)
      ElMessage.success('题目创建成功，已保存为草稿版本')
    } else if (formDialog.questionId !== null) {
      const payload: QuestionUpdatePayload = common
      const updated = await updateQuestion(formDialog.questionId, payload)
      ElMessage.success(
        updated.versionStatus === 'DRAFT' && updated.publishedVersionNo
          ? `已保存为 v${updated.versionNo} 草稿，原发布版本 v${updated.publishedVersionNo} 保持不变`
          : '题目更新成功',
      )
    }
    formDialog.visible = false
    await loadQuestions()
  } catch (error) {
    submitError.value = getErrorMessage(error, '保存题目失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

/* ============================ 详情与版本历史 ============================ */

const detailDialog = reactive<{
  visible: boolean
  loading: boolean
  detail: QuestionDetail | null
  versionLabel: string
}>({
  visible: false,
  loading: false,
  detail: null,
  versionLabel: '',
})

const detailCorrectKeys = computed<string[]>(() =>
  extractStringArray(detailDialog.detail?.answer?.answerData?.correctOptionKeys),
)
const detailScoringPoints = computed<string[]>(() => {
  const detail = detailDialog.detail
  return detail ? scoringPointsOf(detail) : []
})
const detailBlanks = computed<string[][]>(() =>
  extractStringMatrix(detailDialog.detail?.answer?.answerData?.blanks),
)

async function openDetail(row: QuestionListItem) {
  Object.assign(detailDialog, {
    visible: true,
    loading: true,
    detail: null,
    versionLabel: '',
  })
  try {
    detailDialog.detail = await fetchQuestion(row.id)
  } catch (error) {
    detailDialog.visible = false
    ElMessage.error(getErrorMessage(error, '加载题目详情失败，请稍后重试'))
  } finally {
    detailDialog.loading = false
  }
}

const versionDialog = reactive<{
  visible: boolean
  loading: boolean
  questionId: number | null
  questionCode: string
  versions: QuestionVersionSummary[]
  publishedVersionNo: number | null
  latestVersionNo: number | null
}>({
  visible: false,
  loading: false,
  questionId: null,
  questionCode: '',
  versions: [],
  publishedVersionNo: null,
  latestVersionNo: null,
})

const versionViewingNo = ref<number | null>(null)

async function openVersions(target: {
  id: number
  questionCode: string
  publishedVersionNo?: number | null
  latestVersionNo?: number | null
  versionNo?: number
}) {
  Object.assign(versionDialog, {
    visible: true,
    loading: true,
    questionId: target.id,
    questionCode: target.questionCode,
    versions: [],
    publishedVersionNo: target.publishedVersionNo ?? null,
    latestVersionNo: target.latestVersionNo ?? target.versionNo ?? null,
  })
  try {
    versionDialog.versions = await fetchQuestionVersions(target.id)
  } catch (error) {
    versionDialog.visible = false
    ElMessage.error(getErrorMessage(error, '加载版本历史失败，请稍后重试'))
  } finally {
    versionDialog.loading = false
  }
}

async function viewVersion(version: QuestionVersionSummary) {
  if (versionDialog.questionId === null || versionViewingNo.value !== null) {
    return
  }
  versionViewingNo.value = version.versionNo
  try {
    const detail = await fetchQuestionVersion(versionDialog.questionId, version.versionNo)
    versionDialog.visible = false
    Object.assign(detailDialog, {
      visible: true,
      loading: false,
      detail,
      versionLabel: `历史版本 v${version.versionNo}`,
    })
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '加载历史版本失败，请稍后重试'))
  } finally {
    versionViewingNo.value = null
  }
}

/* ============================ 发布 / 归档 / 删除 ============================ */

const busyId = ref<number | null>(null)

async function handlePublish(row: QuestionListItem) {
  try {
    await ElMessageBox.confirm(
      `确定发布题目「${row.questionCode}」的最新草稿版本吗？发布后学生端即可看到该版本${
        row.publishedVersionNo ? `，原发布版本 v${row.publishedVersionNo} 将自动归档保留` : ''
      }。`,
      '发布确认',
      {
        type: 'info',
        confirmButtonText: '确认发布',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }
  busyId.value = row.id
  try {
    await publishQuestion(row.id)
    ElMessage.success('发布成功')
    await loadQuestions()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '发布失败，请稍后重试'))
  } finally {
    busyId.value = null
  }
}

async function handleArchive(row: QuestionListItem) {
  try {
    await ElMessageBox.confirm(
      `确定归档题目「${row.questionCode}」吗？归档后题目只读保留，学生端不再可见，未发布的草稿版本将被删除。`,
      '归档确认',
      {
        type: 'warning',
        confirmButtonText: '确认归档',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }
  busyId.value = row.id
  try {
    await archiveQuestion(row.id)
    ElMessage.success('归档成功')
    await loadQuestions()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '归档失败，请稍后重试'))
  } finally {
    busyId.value = null
  }
}

async function handleDelete(row: QuestionListItem) {
  try {
    await ElMessageBox.confirm(
      `确定删除题目「${row.questionCode}」吗？删除后题目及其全部版本、选项、答案与知识点关联将不可恢复；若仍被作业引用将无法删除。`,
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
  busyId.value = row.id
  try {
    await deleteQuestion(row.id)
    ElMessage.success('删除成功')
    await loadQuestions()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '删除失败，请稍后重试'))
  } finally {
    busyId.value = null
  }
}

onMounted(async () => {
  await loadSubjects()
  await loadQuestions()
})
</script>

<template>
  <div class="question-page" data-testid="question-page">
    <!-- 顶部阶段提示 -->
    <section class="ai-hint" data-testid="question-ai-hint">
      <el-icon class="ai-hint-icon"><InfoFilled /></el-icon>
      <div class="ai-hint-text">
        <strong>题库管理</strong>
        <span>
          当前提供题目、选项、答案、解析与版本的管理能力；AI 自动组题将在第三阶段接入
          <code>ai-tutor-ai</code> 后开放，本期不提供 AI 出题与自动判分。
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
            placeholder="题目编码 / 题干关键字"
            :prefix-icon="Search"
            clearable
            maxlength="128"
            aria-label="题目关键字"
            data-testid="question-keyword-input"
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
            data-testid="question-subject-filter"
            @change="handleSubjectChange"
          >
            <el-option
              v-for="subject in subjects"
              :key="subject.id"
              :label="`${subject.subjectName}（${subject.subjectCode}）`"
              :value="subject.id"
            />
          </el-select>
          <el-select
            v-model="filters.questionType"
            class="filter-select"
            placeholder="全部题型"
            clearable
            value-on-clear=""
            aria-label="题型筛选"
            data-testid="question-type-filter"
            @change="handleSearch"
          >
            <el-option
              v-for="option in QUESTION_TYPE_OPTIONS"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
          <el-select
            v-model="filters.difficulty"
            class="filter-select"
            placeholder="全部难度"
            clearable
            value-on-clear=""
            aria-label="难度筛选"
            data-testid="question-difficulty-filter"
            @change="handleSearch"
          >
            <el-option
              v-for="option in DIFFICULTY_OPTIONS"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
          <el-select
            v-model="filters.grade"
            class="filter-select"
            placeholder="全部年级"
            clearable
            value-on-clear=""
            aria-label="年级筛选"
            data-testid="question-grade-filter"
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
            v-model="filters.status"
            class="filter-select"
            placeholder="全部状态"
            clearable
            value-on-clear=""
            aria-label="状态筛选"
            data-testid="question-status-filter"
            @change="handleSearch"
          >
            <el-option
              v-for="option in QUESTION_STATUS_OPTIONS"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
          <el-tree-select
            v-model="filters.knowledgePointId"
            class="filter-tree"
            :data="filterTreeOptions"
            :loading="filterTreeLoading"
            check-strictly
            filterable
            clearable
            :value-on-clear="null"
            :render-after-expand="false"
            :disabled="typeof filters.subjectId !== 'number'"
            placeholder="全部知识点（先选科目）"
            aria-label="知识点筛选"
            data-testid="question-kp-filter"
            @change="handleSearch"
          />
          <el-button
            type="primary"
            :icon="Search"
            data-testid="question-search-btn"
            @click="handleSearch"
          >
            查询
          </el-button>
          <el-button
            :icon="RefreshLeft"
            :disabled="!hasActiveFilters"
            data-testid="question-reset-btn"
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
          data-testid="question-create-btn"
          @click="openCreate"
        >
          新建题目
        </el-button>
      </div>
    </section>

    <!-- 列表 -->
    <section class="panel table-panel">
      <header class="panel-head">
        <div>
          <h3>
            题目列表
            <span v-if="pagination.total > 0" class="total-badge">共 {{ pagination.total }} 题</span>
          </h3>
          <p>
            数据来自后端 /api/questions（仅当前登录租户）· 列表不返回答案与解析 · 编辑已发布题目会自动创建新草稿版本
          </p>
        </div>
        <el-button
          :icon="Refresh"
          circle
          :loading="loading"
          aria-label="刷新题目列表"
          title="刷新"
          data-testid="question-refresh-btn"
          @click="loadQuestions"
        />
      </header>

      <!-- 科目加载失败 -->
      <div v-if="subjectError" class="state-block error-state" role="alert">
        <strong>科目选项加载失败</strong>
        <p>{{ subjectError }}</p>
        <el-button type="primary" :icon="Refresh" @click="reloadAll">重新加载</el-button>
      </div>

      <!-- 暂无启用科目 -->
      <div v-else-if="!subjectLoading && !subjects.length" class="state-block" data-testid="question-no-subjects">
        <el-empty :image-size="96" description="暂无启用科目，请先到科目管理中创建并启用科目，再维护题库">
          <el-button type="primary" :icon="Plus" @click="router.push('/subjects')">
            前往科目管理
          </el-button>
        </el-empty>
      </div>

      <template v-else>
        <div v-if="loadError" class="state-block error-state" role="alert">
          <strong>题目列表加载失败</strong>
          <p>{{ loadError }}</p>
          <el-button type="primary" :icon="Refresh" @click="loadQuestions">重新加载</el-button>
        </div>

        <template v-else>
          <div class="table-scroll">
            <el-table
              v-loading="loading || subjectLoading"
              :data="rows"
              class="question-table"
              row-key="id"
              element-loading-text="正在加载题目列表…"
              data-testid="question-table"
            >
              <el-table-column label="题目编码" width="150" fixed="left">
                <template #default="{ row }">
                  <span class="question-code">{{ row.questionCode }}</span>
                </template>
              </el-table-column>
              <el-table-column label="题干与知识点" min-width="340">
                <template #default="{ row }">
                  <div class="stem-cell">
                    <el-tooltip
                      :content="row.stem || '—'"
                      placement="top"
                      :show-after="400"
                      popper-class="question-tooltip"
                    >
                      <span class="stem-text">{{ row.stem || '—' }}</span>
                    </el-tooltip>
                    <div class="kp-tags">
                      <el-tag
                        v-for="point in row.knowledgePoints"
                        :key="point.id"
                        size="small"
                        effect="plain"
                        round
                      >
                        {{ point.pointName }}
                      </el-tag>
                      <span v-if="!row.knowledgePoints?.length" class="muted">未关联知识点</span>
                    </div>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="科目" width="130">
                <template #default="{ row }">
                  <span class="subject-name">{{ row.subjectName || '—' }}</span>
                </template>
              </el-table-column>
              <el-table-column label="题型" width="96">
                <template #default="{ row }">
                  <el-tag size="small" effect="light" type="primary">
                    {{ questionTypeLabel(row.questionType) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="难度" width="92">
                <template #default="{ row }">
                  <el-tag
                    v-if="typeof row.difficulty === 'number'"
                    size="small"
                    :type="difficultyTagType(row.difficulty)"
                    effect="light"
                  >
                    {{ difficultyLabel(row.difficulty) }}
                  </el-tag>
                  <span v-else class="muted">—</span>
                </template>
              </el-table-column>
              <el-table-column label="适用年级" width="140">
                <template #default="{ row }">
                  <span class="grade-text">
                    {{ gradeRangeLabel(row.gradeMin ?? undefined, row.gradeMax ?? undefined) }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="状态与版本" width="190">
                <template #default="{ row }">
                  <div class="status-cell">
                    <el-tag
                      size="small"
                      :type="questionStatusTagType(row.status)"
                      effect="light"
                    >
                      {{ questionStatusLabel(row.status) }}
                    </el-tag>
                    <div class="version-line">
                      <span>最新 v{{ row.latestVersionNo ?? '—' }}</span>
                      <span v-if="row.publishedVersionNo">
                        · 已发布 v{{ row.publishedVersionNo }}
                      </span>
                      <el-tag
                        v-if="row.hasDraft"
                        size="small"
                        type="warning"
                        effect="plain"
                        round
                        class="draft-tag"
                      >
                        有待发布草稿
                      </el-tag>
                    </div>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="更新时间" width="140">
                <template #default="{ row }">
                  <span class="time-text">{{ formatDateTime(row.updatedAt) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="248" fixed="right">
                <template #default="{ row }">
                  <div class="row-actions">
                    <el-button
                      link
                      type="primary"
                      :icon="View"
                      :data-testid="`question-detail-${row.id}`"
                      @click="openDetail(row)"
                    >
                      详情
                    </el-button>
                    <el-button
                      link
                      type="primary"
                      :icon="EditPen"
                      :loading="editingId === row.id"
                      :disabled="row.status === 'ARCHIVED'"
                      :data-testid="`question-edit-${row.id}`"
                      @click="openEdit(row)"
                    >
                      编辑
                    </el-button>
                    <el-button
                      v-if="row.hasDraft && row.status !== 'ARCHIVED'"
                      link
                      type="success"
                      :icon="Promotion"
                      :loading="busyId === row.id"
                      :data-testid="`question-publish-${row.id}`"
                      @click="handlePublish(row)"
                    >
                      发布
                    </el-button>
                    <el-button
                      v-if="row.status === 'PUBLISHED'"
                      link
                      type="warning"
                      :loading="busyId === row.id"
                      :data-testid="`question-archive-${row.id}`"
                      @click="handleArchive(row)"
                    >
                      归档
                    </el-button>
                    <el-button
                      link
                      type="danger"
                      :icon="Delete"
                      :loading="busyId === row.id"
                      :data-testid="`question-delete-${row.id}`"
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
                    :description="hasActiveFilters ? '没有符合筛选条件的题目，试试调整条件或重置' : '暂无题目，点击右上角「新建题目」开始维护题库'"
                  />
                </div>
              </template>
            </el-table>
          </div>

          <div class="table-footnote">
            <span>
              题目状态与版本状态独立流转：草稿 / 已发布 / 已归档；已发布版本不可修改，编辑自动创建新草稿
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
              data-testid="question-pagination"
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
      :title="isEditMode ? '编辑题目' : '新建题目'"
      width="min(880px, calc(100vw - 24px))"
      top="5vh"
      :close-on-click-modal="false"
      class="question-dialog"
      data-testid="question-form-dialog"
    >
      <div v-if="submitError" class="submit-alert" role="alert">
        <el-alert :title="submitError" type="error" :closable="false" show-icon />
      </div>

      <div v-if="isEditMode && formDialog.editDetail" class="dialog-context">
        <span>
          <span class="context-label">题目编码</span>
          <strong>{{ formDialog.editDetail.questionCode }}</strong>
        </span>
        <span>
          <span class="context-label">所属科目</span>
          <strong>{{ formDialog.editDetail.subjectName || '—' }}</strong>
        </span>
        <span>
          <span class="context-label">题型</span>
          <strong>{{ questionTypeLabel(formDialog.editDetail.questionType) }}</strong>
        </span>
        <span>
          <span class="context-label">当前状态</span>
          <el-tag size="small" :type="questionStatusTagType(formDialog.editDetail.status)" effect="light">
            {{ questionStatusLabel(formDialog.editDetail.status) }}
          </el-tag>
        </span>
        <p class="context-note">
          题目编码、所属科目与题型创建后不可修改。{{
            formDialog.editDetail.status === 'PUBLISHED'
              ? '当前题目已发布，保存后将自动创建新的草稿版本，原发布版本保持不变。'
              : '保存后将更新当前草稿版本。'
          }}
        </p>
      </div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="question-form"
      >
        <div class="form-grid">
          <el-form-item v-if="!isEditMode" label="所属科目" prop="subjectId">
            <el-select
              v-model="form.subjectId"
              class="full-width"
              placeholder="请选择所属科目"
              filterable
              :loading="subjectLoading"
              data-testid="question-form-subject"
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
          <el-form-item v-if="!isEditMode" label="题目编码" prop="questionCode">
            <el-input
              v-model="form.questionCode"
              placeholder="如 MATH-7-0001，租户内唯一"
              maxlength="64"
              clearable
              data-testid="question-form-code"
            />
          </el-form-item>
          <el-form-item v-if="!isEditMode" label="题型" prop="questionType">
            <el-select
              v-model="form.questionType"
              class="full-width"
              placeholder="请选择题型"
              data-testid="question-form-type"
              @change="handleFormTypeChange"
            >
              <el-option
                v-for="option in QUESTION_TYPE_OPTIONS"
                :key="option.value"
                :label="option.label"
                :value="option.value"
              />
            </el-select>
          </el-form-item>

          <el-form-item label="题干" prop="stem" class="form-item-full">
            <el-input
              v-model="form.stem"
              type="textarea"
              :autosize="{ minRows: 3, maxRows: 8 }"
              placeholder="请输入题干内容，可包含公式或填空下划线 ____"
              maxlength="20000"
              show-word-limit
              data-testid="question-form-stem"
            />
          </el-form-item>

          <el-form-item label="难度" prop="difficulty">
            <el-select
              v-model="form.difficulty"
              class="full-width"
              placeholder="请选择难度"
              data-testid="question-form-difficulty"
            >
              <el-option
                v-for="option in DIFFICULTY_OPTIONS"
                :key="option.value"
                :label="`${option.value} · ${option.label}`"
                :value="option.value"
              />
            </el-select>
          </el-form-item>

          <el-form-item label="适用年级" required>
            <div class="grade-range">
              <el-form-item prop="gradeMin" class="grade-item">
                <el-select
                  v-model="form.gradeMin"
                  placeholder="最低年级"
                  :disabled="!formSubject"
                  data-testid="question-form-grade-min"
                >
                  <el-option
                    v-for="grade in formGradeOptions"
                    :key="grade.value"
                    :label="grade.label"
                    :value="grade.value"
                  />
                </el-select>
              </el-form-item>
              <span class="grade-sep">至</span>
              <el-form-item prop="gradeMax" class="grade-item">
                <el-select
                  v-model="form.gradeMax"
                  placeholder="最高年级"
                  :disabled="!formSubject"
                  data-testid="question-form-grade-max"
                >
                  <el-option
                    v-for="grade in formGradeOptions"
                    :key="grade.value"
                    :label="grade.label"
                    :value="grade.value"
                  />
                </el-select>
              </el-form-item>
            </div>
            <p v-if="formSubject" class="field-hint">
              所属科目适用年级范围：{{ gradeRangeLabel(formSubject.gradeMin, formSubject.gradeMax) }}
            </p>
          </el-form-item>

          <el-form-item label="关联知识点" prop="knowledgePointIds" class="form-item-full">
            <el-tree-select
              v-model="form.knowledgePointIds"
              class="full-width"
              :data="formKnowledgeOptions"
              :loading="formKnowledgeLoading"
              multiple
              show-checkbox
              check-strictly
              filterable
              clearable
              collapse-tags
              collapse-tags-tooltip
              :render-after-expand="false"
              :disabled="!form.subjectId"
              placeholder="请选择关联知识点（可多选，至少一个）"
              data-testid="question-form-kps"
            />
            <p class="field-hint">
              仅可选择与题目同科目的知识点；知识点关联按版本保存，发布后对应版本关联生效。
            </p>
          </el-form-item>

          <!-- 选择题选项 -->
          <template v-if="isChoiceType(form.questionType)">
            <el-form-item class="form-item-full" label="选项与正确答案">
              <div class="option-editor" data-testid="question-form-options">
                <div
                  v-for="(option, index) in form.options"
                  :key="index"
                  class="option-row"
                >
                  <el-select
                    v-model="option.optionKey"
                    class="option-key-select"
                    placeholder="Key"
                    :data-testid="`question-form-option-key-${index}`"
                  >
                    <el-option
                      v-for="key in optionKeyOptions"
                      :key="key"
                      :label="key"
                      :value="key"
                    />
                  </el-select>
                  <el-input
                    v-model="option.optionContent"
                    class="option-content-input"
                    :placeholder="`选项 ${option.optionKey || index + 1} 内容`"
                    maxlength="5000"
                    :data-testid="`question-form-option-content-${index}`"
                  />
                  <el-button
                    :icon="Delete"
                    circle
                    plain
                    type="danger"
                    :disabled="form.options.length <= 1"
                    aria-label="删除选项"
                    :data-testid="`question-form-option-remove-${index}`"
                    @click="removeOption(index)"
                  />
                </div>
                <el-button
                  :icon="Plus"
                  plain
                  size="small"
                  :disabled="form.options.length >= 8"
                  data-testid="question-form-add-option"
                  @click="addOption"
                >
                  添加选项（最多 8 个）
                </el-button>
              </div>
              <div class="answer-choice-block">
                <template v-if="form.questionType === 'SINGLE_CHOICE'">
                  <span class="answer-label">正确选项（单选）</span>
                  <el-radio-group
                    v-model="form.correctSingleIndex"
                    data-testid="question-form-single-answer"
                  >
                    <el-radio
                      v-for="(option, index) in form.options"
                      :key="index"
                      :value="index"
                      border
                    >
                      {{ option.optionKey || `选项 ${index + 1}` }}
                    </el-radio>
                  </el-radio-group>
                </template>
                <template v-else>
                  <span class="answer-label">正确选项（多选，至少 2 个）</span>
                  <el-checkbox-group
                    v-model="form.correctMultipleIndexes"
                    data-testid="question-form-multiple-answer"
                  >
                    <el-checkbox
                      v-for="(option, index) in form.options"
                      :key="index"
                      :value="index"
                      border
                    >
                      {{ option.optionKey || `选项 ${index + 1}` }}
                    </el-checkbox>
                  </el-checkbox-group>
                </template>
              </div>
            </el-form-item>
          </template>

          <!-- 判断题 -->
          <el-form-item v-if="form.questionType === 'TRUE_FALSE'" label="判断题答案" class="form-item-full">
            <el-radio-group v-model="form.trueFalseValue" data-testid="question-form-truefalse-answer">
              <el-radio :value="true" border>正确（true）</el-radio>
              <el-radio :value="false" border>错误（false）</el-radio>
            </el-radio-group>
          </el-form-item>

          <!-- 填空题 -->
          <el-form-item v-if="form.questionType === 'FILL_BLANK'" label="填空答案（每个空至少 1 个可接受答案）" class="form-item-full">
            <div class="blanks-editor" data-testid="question-form-blanks">
              <div v-for="(blank, index) in form.blanks" :key="index" class="blank-row">
                <span class="blank-index">第 {{ index + 1 }} 空</span>
                <el-select
                  v-model="form.blanks[index]"
                  class="blank-select"
                  multiple
                  filterable
                  allow-create
                  default-first-option
                  clearable
                  placeholder="输入可接受答案后回车，可添加多个同义答案"
                  :data-testid="`question-form-blank-select-${index}`"
                >
                  <el-option
                    v-for="item in blank"
                    :key="item"
                    :label="item"
                    :value="item"
                  />
                </el-select>
                <el-button
                  :icon="Delete"
                  circle
                  plain
                  type="danger"
                  :disabled="form.blanks.length <= 1"
                  aria-label="删除该空"
                  @click="removeBlank(index)"
                />
              </div>
              <el-button
                :icon="Plus"
                plain
                size="small"
                data-testid="question-form-add-blank"
                @click="addBlank"
              >
                添加空
              </el-button>
            </div>
          </el-form-item>

          <!-- 解答题评分要点 -->
          <el-form-item v-if="form.questionType === 'SHORT_ANSWER'" label="评分要点（可选）" class="form-item-full">
            <div class="points-editor" data-testid="question-form-scoring-points">
              <div
                v-for="(_, index) in form.scoringPoints"
                :key="index"
                class="scoring-point-row"
              >
                <el-input
                  v-model="form.scoringPoints[index]"
                  :placeholder="`评分要点 ${index + 1}`"
                  maxlength="500"
                  :data-testid="`question-form-scoring-point-${index}`"
                />
                <el-button
                  :icon="Delete"
                  circle
                  plain
                  type="danger"
                  aria-label="删除评分要点"
                  @click="removeScoringPoint(index)"
                />
              </div>
              <el-button
                :icon="Plus"
                plain
                size="small"
                data-testid="question-form-add-scoring-point"
                @click="addScoringPoint"
              >
                添加评分要点
              </el-button>
            </div>
          </el-form-item>

          <!-- 参考答案 -->
          <el-form-item
            :label="form.questionType === 'SHORT_ANSWER' ? '参考答案（必填）' : '参考答案（可选）'"
            class="form-item-full"
          >
            <el-input
              v-model="form.referenceAnswer"
              type="textarea"
              :autosize="{ minRows: 2, maxRows: 6 }"
              :placeholder="
                form.questionType === 'SHORT_ANSWER'
                  ? '请输入解答题参考答案'
                  : '留空时由服务端根据答案自动生成（如单选为正确选项、判断为正确/错误）'
              "
              maxlength="10000"
              data-testid="question-form-reference-answer"
            />
          </el-form-item>

          <!-- 解析与评分标准 -->
          <el-form-item label="解析（可选）" class="form-item-full">
            <el-input
              v-model="form.explanation"
              type="textarea"
              :autosize="{ minRows: 2, maxRows: 6 }"
              placeholder="请输入答案解析，仅教师端可见，不会返回给学生端"
              maxlength="10000"
              data-testid="question-form-explanation"
            />
          </el-form-item>

          <el-form-item
            v-if="form.questionType === 'SHORT_ANSWER'"
            label="评分标准（可选）"
            class="form-item-full"
          >
            <el-input
              v-model="form.scoringRubric"
              type="textarea"
              :autosize="{ minRows: 2, maxRows: 6 }"
              placeholder="请输入主观题评分标准或得分细则"
              maxlength="10000"
              data-testid="question-form-scoring-rubric"
            />
          </el-form-item>
        </div>
      </el-form>

      <template #footer>
        <div class="dialog-footer">
          <el-button :disabled="submitting" @click="formDialog.visible = false">取消</el-button>
          <el-button
            type="primary"
            :loading="submitting"
            data-testid="question-form-submit"
            @click="handleSubmit"
          >
            {{ isEditMode ? '保存修改' : '创建题目' }}
          </el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 详情对话框 -->
    <el-dialog
      v-model="detailDialog.visible"
      :title="detailDialog.versionLabel ? `题目详情 · ${detailDialog.versionLabel}` : '题目详情'"
      width="min(800px, calc(100vw - 24px))"
      top="5vh"
      class="question-dialog"
      data-testid="question-detail-dialog"
    >
      <div v-loading="detailDialog.loading" class="detail-body">
        <template v-if="detailDialog.detail">
          <div class="detail-context">
            <span class="question-code">{{ detailDialog.detail.questionCode }}</span>
            <el-tag size="small" type="primary" effect="light">
              {{ questionTypeLabel(detailDialog.detail.questionType) }}
            </el-tag>
            <el-tag
              size="small"
              :type="questionStatusTagType(detailDialog.detail.status)"
              effect="light"
            >
              {{ questionStatusLabel(detailDialog.detail.status) }}
            </el-tag>
            <el-tag
              size="small"
              :type="questionStatusTagType(detailDialog.detail.versionStatus)"
              effect="plain"
            >
              当前版本 v{{ detailDialog.detail.versionNo }} · {{ questionStatusLabel(detailDialog.detail.versionStatus) }}
            </el-tag>
            <el-tag
              v-if="detailDialog.detail.publishedVersionNo"
              size="small"
              type="success"
              effect="plain"
            >
              已发布 v{{ detailDialog.detail.publishedVersionNo }}
            </el-tag>
            <el-tag
              v-if="detailDialog.detail.hasDraft"
              size="small"
              type="warning"
              effect="plain"
            >
              存在待发布草稿
            </el-tag>
          </div>

          <div class="detail-section">
            <h4>题干</h4>
            <p class="detail-stem">{{ detailDialog.detail.stem }}</p>
          </div>

          <div v-if="detailDialog.detail.options.length" class="detail-section">
            <h4>选项</h4>
            <ul class="detail-options">
              <li
                v-for="option in detailDialog.detail.options"
                :key="option.optionKey"
                :class="{ 'option-correct': detailCorrectKeys.includes(option.optionKey) }"
              >
                <span class="option-key">{{ option.optionKey }}</span>
                <span class="option-content">{{ option.optionContent }}</span>
                <el-tag
                  v-if="detailCorrectKeys.includes(option.optionKey)"
                  size="small"
                  type="success"
                  effect="plain"
                  round
                >
                  正确
                </el-tag>
              </li>
            </ul>
          </div>

          <div class="detail-section">
            <h4>答案与解析 <span class="teacher-only-tag">仅教师端可见</span></h4>
            <dl class="detail-answer">
              <template v-if="detailDialog.detail.answer">
                <dt>正确答案</dt>
                <dd data-testid="question-detail-answer-summary">
                  {{ formatAnswerSummary(detailDialog.detail) }}
                </dd>
                <template v-if="detailBlanks.length">
                  <dt>可接受答案</dt>
                  <dd>
                    <div v-for="(blank, index) in detailBlanks" :key="index" class="blank-answer-row">
                      第 {{ index + 1 }} 空：
                      <el-tag
                        v-for="item in blank"
                        :key="item"
                        size="small"
                        effect="plain"
                        class="blank-answer-tag"
                      >
                        {{ item }}
                      </el-tag>
                    </div>
                  </dd>
                </template>
                <template v-if="detailScoringPoints.length">
                  <dt>评分要点</dt>
                  <dd>
                    <ol class="scoring-point-list">
                      <li v-for="(point, index) in detailScoringPoints" :key="index">{{ point }}</li>
                    </ol>
                  </dd>
                </template>
                <dt>参考答案</dt>
                <dd>{{ detailDialog.detail.answer.referenceAnswer || '—' }}</dd>
                <dt>解析</dt>
                <dd class="pre-line">{{ detailDialog.detail.answer.explanation || '暂无解析' }}</dd>
                <dt>评分标准</dt>
                <dd class="pre-line">{{ detailDialog.detail.answer.scoringRubric || '暂无' }}</dd>
              </template>
              <template v-else>
                <dd>暂无答案记录</dd>
              </template>
            </dl>
          </div>

          <div class="detail-section">
            <h4>基础信息</h4>
            <dl class="detail-meta">
              <dt>所属科目</dt>
              <dd>{{ detailDialog.detail.subjectName || '—' }}</dd>
              <dt>难度</dt>
              <dd>{{ difficultyLabel(detailDialog.detail.difficulty) }}（{{ detailDialog.detail.difficulty }}）</dd>
              <dt>适用年级</dt>
              <dd>{{ gradeRangeLabel(detailDialog.detail.gradeMin, detailDialog.detail.gradeMax) }}</dd>
              <dt>知识点</dt>
              <dd>
                <el-tag
                  v-for="point in detailDialog.detail.knowledgePoints"
                  :key="point.id"
                  size="small"
                  effect="plain"
                  round
                  class="kp-tag"
                >
                  {{ point.pointName }}（{{ point.pointCode }}）
                </el-tag>
                <span v-if="!detailDialog.detail.knowledgePoints.length">—</span>
              </dd>
              <dt>发布时间</dt>
              <dd>{{ formatDateTime(detailDialog.detail.publishedAt) }}</dd>
              <dt>创建时间</dt>
              <dd>{{ formatDateTime(detailDialog.detail.createdAt) }}</dd>
              <dt>更新时间</dt>
              <dd>{{ formatDateTime(detailDialog.detail.updatedAt) }}</dd>
            </dl>
          </div>
        </template>
      </div>
      <template #footer>
        <div class="dialog-footer">
          <el-button
            v-if="detailDialog.detail"
            :icon="Clock"
            data-testid="question-detail-versions-btn"
            @click="openVersions(detailDialog.detail)"
          >
            版本历史
          </el-button>
          <el-button type="primary" @click="detailDialog.visible = false">关闭</el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 版本历史对话框 -->
    <el-dialog
      v-model="versionDialog.visible"
      :title="`版本历史 · ${versionDialog.questionCode}`"
      width="min(760px, calc(100vw - 24px))"
      top="6vh"
      class="question-dialog"
      data-testid="question-version-dialog"
    >
      <div v-loading="versionDialog.loading" class="version-body">
        <p class="version-tip">
          已发布版本不可原地修改；每次编辑已发布题目都会生成新的草稿版本，发布新版本后旧发布版本自动归档保留。
        </p>
        <div class="table-scroll version-table-scroll">
          <el-table :data="versionDialog.versions" class="version-table" size="small">
            <el-table-column label="版本" width="86">
              <template #default="{ row }">
                <strong>v{{ row.versionNo }}</strong>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag
                  size="small"
                  :type="questionStatusTagType(row.status)"
                  effect="light"
                >
                  {{ questionStatusLabel(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="题干" min-width="220">
              <template #default="{ row }">
                <span class="version-stem">{{ row.stem }}</span>
              </template>
            </el-table-column>
            <el-table-column label="发布时间" width="140">
              <template #default="{ row }">
                <span class="time-text">{{ formatDateTime(row.publishedAt) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="88" fixed="right">
              <template #default="{ row }">
                <el-button
                  link
                  type="primary"
                  :icon="View"
                  :loading="versionViewingNo === row.versionNo"
                  :data-testid="`question-version-view-${row.versionNo}`"
                  @click="viewVersion(row)"
                >
                  查看
                </el-button>
              </template>
            </el-table-column>
            <template #empty>
              <el-empty :image-size="72" description="暂无版本记录" />
            </template>
          </el-table>
        </div>
      </div>
      <template #footer>
        <div class="dialog-footer">
          <el-button type="primary" @click="versionDialog.visible = false">关闭</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.question-page {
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
  width: 200px;
}

.filter-subject {
  width: 190px;
}

.filter-select {
  width: 128px;
}

.filter-tree {
  width: 200px;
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

.question-table {
  min-width: 1520px;
  --el-table-border-color: #eef2f7;
  --el-table-header-bg-color: #f8f9fc;
  --el-table-header-text-color: #64748b;
  --el-table-row-hover-bg-color: #fafbff;
  --el-table-bg-color: transparent;
  --el-table-tr-bg-color: transparent;
}

.question-table :deep(th.el-table__cell) {
  font-size: 12px;
  font-weight: 600;
}

.question-table :deep(td.el-table__cell) {
  color: var(--ink-700);
  font-size: 13px;
}

.question-table :deep(.el-table__empty-block) {
  min-height: 220px;
}

.question-code {
  color: var(--ink-700);
  font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', monospace;
  font-size: 12px;
  font-weight: 600;
  word-break: break-all;
}

.stem-cell {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.stem-text {
  display: -webkit-box;
  overflow: hidden;
  color: var(--ink-900);
  font-size: 13px;
  font-weight: 500;
  line-height: 1.5;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.kp-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  align-items: center;
}

.kp-tags :deep(.el-tag) {
  max-width: 180px;
  overflow: hidden;
  text-overflow: ellipsis;
}

.subject-name {
  font-size: 12.5px;
}

.grade-text,
.time-text {
  font-size: 12.5px;
}

.status-cell {
  display: flex;
  flex-direction: column;
  gap: 5px;
  align-items: flex-start;
}

.version-line {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 5px;
  align-items: center;
  color: var(--ink-500);
  font-size: 11.5px;
  line-height: 1.5;
}

.draft-tag {
  margin-left: 2px;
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
  gap: 10px;
  align-items: center;
  justify-content: space-between;
  padding-top: 14px;
  color: var(--ink-400);
  font-size: 12px;
}

.table-footnote :deep(.el-pagination) {
  flex-wrap: wrap;
  row-gap: 6px;
}

/* ============ 弹窗表单 ============ */
.submit-alert {
  margin-bottom: 14px;
}

.dialog-context {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 22px;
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

.context-note {
  flex-basis: 100%;
  margin: 0;
  color: var(--ink-500);
  font-size: 12px;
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

.question-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.question-form :deep(.el-form-item__label) {
  padding-bottom: 6px;
  color: var(--ink-700);
  font-size: 13px;
  font-weight: 600;
  line-height: 1.2;
}

.question-form :deep(.el-select__wrapper),
.question-form :deep(.el-input__wrapper) {
  border-radius: 10px;
}

.grade-range {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  width: 100%;
}

.grade-item {
  flex: 1;
  min-width: 0;
  margin-bottom: 0 !important;
}

.grade-sep {
  padding-top: 6px;
  color: var(--ink-400);
  font-size: 12px;
}

.field-hint {
  width: 100%;
  margin: 6px 0 0;
  color: var(--ink-400);
  font-size: 12px;
  line-height: 1.55;
}

.option-editor,
.blanks-editor,
.points-editor {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
}

.option-row {
  display: flex;
  gap: 8px;
  align-items: center;
}

.option-key-select {
  width: 82px;
  flex-shrink: 0;
}

.option-content-input {
  flex: 1;
  min-width: 0;
}

.answer-choice-block {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 10px 12px;
  margin-top: 4px;
  background: #f8f9fc;
  border: 1px solid #eef2f7;
  border-radius: 12px;
}

.answer-label {
  color: var(--ink-700);
  font-size: 12.5px;
  font-weight: 600;
}

.answer-choice-block :deep(.el-radio-group),
.answer-choice-block :deep(.el-checkbox-group) {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.answer-choice-block :deep(.el-radio),
.answer-choice-block :deep(.el-checkbox) {
  margin-right: 0;
}

.blank-row {
  display: flex;
  gap: 8px;
  align-items: center;
}

.blank-index {
  flex-shrink: 0;
  width: 54px;
  color: var(--ink-500);
  font-size: 12.5px;
  font-weight: 600;
}

.blank-select {
  flex: 1;
  min-width: 0;
}

.scoring-point-row {
  display: flex;
  gap: 8px;
  align-items: center;
}

.scoring-point-row .el-input {
  flex: 1;
}

.dialog-footer {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  justify-content: flex-end;
}

.dialog-footer :deep(.el-button + .el-button) {
  margin-left: 0;
}

:global(.question-dialog) {
  border-radius: 18px;
}

:global(.question-dialog .el-dialog__header) {
  padding: 20px 22px 8px;
}

:global(.question-dialog .el-dialog__title) {
  color: var(--ink-900);
  font-size: 17px;
  font-weight: 700;
}

:global(.question-dialog .el-dialog__body) {
  max-height: 68vh;
  padding: 10px 22px 4px;
  overflow-y: auto;
}

:global(.question-dialog .el-dialog__footer) {
  padding: 12px 22px 20px;
}

/* ============ 详情与版本 ============ */
.detail-body {
  min-height: 120px;
}

.detail-context {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 8px;
  align-items: center;
  padding-bottom: 12px;
  margin-bottom: 14px;
  border-bottom: 1px solid #eef2f7;
}

.detail-section {
  margin-bottom: 16px;
}

.detail-section h4 {
  display: flex;
  gap: 8px;
  align-items: center;
  margin: 0 0 8px;
  color: var(--ink-900);
  font-size: 13.5px;
  font-weight: 700;
}

.teacher-only-tag {
  padding: 1px 7px;
  color: #b45309;
  font-size: 11px;
  font-weight: 600;
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 999px;
}

.detail-stem {
  margin: 0;
  padding: 12px 14px;
  color: var(--ink-900);
  font-size: 14px;
  line-height: 1.75;
  white-space: pre-wrap;
  word-break: break-word;
  background: #f8f9fc;
  border: 1px solid #eef2f7;
  border-radius: 12px;
}

.detail-options {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 0;
  margin: 0;
  list-style: none;
}

.detail-options li {
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 8px 12px;
  background: #ffffff;
  border: 1px solid #eef2f7;
  border-radius: 10px;
}

.detail-options li.option-correct {
  background: #f0fdf4;
  border-color: #bbf7d0;
}

.option-key {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  flex-shrink: 0;
  color: var(--brand-600);
  font-size: 12.5px;
  font-weight: 700;
  background: var(--brand-50);
  border-radius: 999px;
}

.option-content {
  flex: 1;
  min-width: 0;
  color: var(--ink-900);
  font-size: 13px;
  line-height: 1.55;
  white-space: pre-wrap;
  word-break: break-word;
}

.detail-answer,
.detail-meta {
  display: grid;
  grid-template-columns: 96px minmax(0, 1fr);
  gap: 8px 12px;
  margin: 0;
  font-size: 12.5px;
  line-height: 1.65;
}

.detail-answer dt,
.detail-meta dt {
  color: var(--ink-400);
  font-weight: 600;
}

.detail-answer dd,
.detail-meta dd {
  margin: 0;
  color: var(--ink-700);
  word-break: break-word;
}

.pre-line {
  white-space: pre-wrap;
}

.blank-answer-row {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  align-items: center;
  line-height: 1.9;
}

.blank-answer-tag {
  margin-right: 4px;
}

.scoring-point-list {
  padding-left: 18px;
  margin: 0;
}

.kp-tag {
  margin: 0 6px 4px 0;
}

.version-body {
  min-height: 120px;
}

.version-tip {
  margin: 0 0 12px;
  color: var(--ink-500);
  font-size: 12px;
  line-height: 1.6;
}

.version-table-scroll {
  min-width: 0;
}

.version-table {
  min-width: 620px;
  --el-table-border-color: #eef2f7;
  --el-table-header-bg-color: #f8f9fc;
  --el-table-header-text-color: #64748b;
}

.version-stem {
  display: -webkit-box;
  overflow: hidden;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.muted {
  color: var(--ink-400);
  font-size: 12px;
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

  .filter-keyword,
  .filter-subject,
  .filter-tree {
    grid-column: 1 / -1;
    width: 100%;
  }

  .filter-select {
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

  .panel-head {
    align-items: flex-start;
  }

  .form-grid {
    grid-template-columns: 1fr;
  }

  .detail-answer,
  .detail-meta {
    grid-template-columns: 1fr;
    gap: 2px 0;
  }

  .detail-answer dt,
  .detail-meta dt {
    margin-top: 8px;
  }

  .blank-row {
    flex-wrap: wrap;
  }

  .blank-index {
    width: 100%;
  }

  .blank-select {
    flex: 1 1 180px;
  }

  :global(.question-dialog .el-dialog__header) {
    padding: 16px 16px 6px;
  }

  :global(.question-dialog .el-dialog__body) {
    max-height: 72vh;
    padding: 8px 16px 4px;
  }

  :global(.question-dialog .el-dialog__footer) {
    padding: 10px 16px 16px;
  }
}
</style>
