/**
 * 与后端 com.aitutor.common.api.ApiResponse 对应的统一响应结构。
 */
export interface ApiResponse<T> {
  code: number
  message: string
  data: T
  traceId?: string
  timestamp: number
}

/**
 * 与后端 com.aitutor.common.api.PageResponse 对应的分页结构。
 */
export interface PageResponse<T> {
  records: T[]
  total: number
  page: number
  size: number
}

export interface ModuleDescriptor {
  name: string
  description: string
}

export interface HealthInfo {
  status: 'UP' | 'DOWN'
  service: string
  version: string
  timestamp: string
  database: {
    status: 'UP' | 'DOWN'
    latencyMs: number
  }
  modules: ModuleDescriptor[]
}

/* ============================ 认证 ============================ */

export interface LoginRequest {
  tenantCode: string
  username: string
  password: string
}

/**
 * 与后端 com.aitutor.system.dto.UserInfo 对应，不包含密码等敏感字段。
 */
export interface UserInfo {
  id: number
  tenantId: number
  tenantCode: string
  tenantName?: string
  username: string
  nickname?: string
  email?: string
  roleCode: string
}

export interface LoginResponse {
  token: string
  tokenType: string
  expiresIn: number
  user: UserInfo
}

/* ============================ 学生档案 ============================ */

export interface Student {
  id: number
  tenantId: number
  userId?: number | null
  studentNo: string
  name: string
  nickname?: string
  gender: number
  birthDate?: string
  grade?: string
  school?: string
  avatarUrl?: string
  guardianName?: string
  guardianPhone?: string
  status: number
  remark?: string
  createdAt: string
  updatedAt: string
}

/**
 * 与后端 StudentRequest 对应：新增与更新均为全量提交可编辑字段。
 */
export interface StudentPayload {
  studentNo: string
  name: string
  userId?: number | null
  nickname: string | null
  gender: number
  birthDate: string | null
  grade: string | null
  school: string | null
  avatarUrl: string | null
  guardianName: string | null
  guardianPhone: string | null
  status: number
  remark: string | null
}

export interface StudentQuery {
  page: number
  size: number
  keyword?: string
  grade?: string
  status?: number
}

/* ============================ 科目管理 ============================ */

export type EducationStage = 'PRIMARY' | 'JUNIOR' | 'SENIOR'

export interface Subject {
  id: number
  tenantId: number
  subjectCode: string
  subjectName: string
  educationStage: EducationStage
  gradeMin: number
  gradeMax: number
  description?: string
  status: number
  createdAt: string
  updatedAt: string
}

export interface SubjectPayload {
  subjectCode: string
  subjectName: string
  educationStage: EducationStage
  gradeMin: number
  gradeMax: number
  description: string | null
  status: number
}

export interface SubjectQuery {
  page: number
  size: number
  keyword?: string
  educationStage?: EducationStage
  grade?: number
  status?: number
}

/* ============================ 知识点管理 ============================ */

export interface KnowledgePoint {
  id: number
  tenantId: number
  subjectId: number
  parentId?: number
  pointCode: string
  pointName: string
  description?: string
  gradeMin: number
  gradeMax: number
  difficulty: number
  sortOrder: number
  status: number
  createdAt: string
  updatedAt: string
}

export interface KnowledgePointNode extends KnowledgePoint {
  children: KnowledgePointNode[]
}

export interface KnowledgePointTreeQuery {
  subjectId: number
  grade?: number
  status?: number
  keyword?: string
}

export interface KnowledgePointCreatePayload {
  subjectId: number
  parentId: number | null
  pointCode: string
  pointName: string
  description: string | null
  gradeMin: number
  gradeMax: number
  difficulty: number
  sortOrder: number | null
  status: number
}

export interface KnowledgePointUpdatePayload {
  pointCode: string
  pointName: string
  description: string | null
  gradeMin: number
  gradeMax: number
  difficulty: number
  sortOrder: number | null
  status: number
}

export interface KnowledgePointMovePayload {
  parentId: number | null
  sortOrder?: number | null
}

/* ============================ 题库管理 ============================ */

export type QuestionType =
  | 'SINGLE_CHOICE'
  | 'MULTIPLE_CHOICE'
  | 'TRUE_FALSE'
  | 'FILL_BLANK'
  | 'SHORT_ANSWER'

export type QuestionStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED'

export interface QuestionOption {
  optionKey: string
  optionContent: string
  sortOrder: number
}

export interface QuestionAnswer {
  answerData: Record<string, unknown>
  referenceAnswer?: string | null
  explanation?: string | null
  scoringRubric?: string | null
}

export interface QuestionKnowledgePoint {
  id: number
  pointCode: string
  pointName: string
}

export interface QuestionListItem {
  id: number
  tenantId: number
  subjectId: number
  subjectName?: string | null
  questionCode: string
  questionType: QuestionType
  status: QuestionStatus
  latestVersionNo?: number | null
  latestVersionStatus?: QuestionStatus | null
  publishedVersionNo?: number | null
  hasDraft: boolean
  stem?: string | null
  difficulty?: number | null
  gradeMin?: number | null
  gradeMax?: number | null
  knowledgePoints: QuestionKnowledgePoint[]
  createdAt: string
  updatedAt: string
}

export interface QuestionDetail {
  id: number
  tenantId: number
  subjectId: number
  subjectName?: string | null
  questionCode: string
  questionType: QuestionType
  status: QuestionStatus
  versionId: number
  versionNo: number
  versionStatus: QuestionStatus
  stem: string
  difficulty: number
  gradeMin: number
  gradeMax: number
  knowledgePointIds: number[]
  knowledgePoints: QuestionKnowledgePoint[]
  options: QuestionOption[]
  answer?: QuestionAnswer | null
  publishedVersionNo?: number | null
  latestVersionNo?: number | null
  hasDraft: boolean
  publishedAt?: string | null
  createdAt: string
  updatedAt: string
}

export interface QuestionVersionSummary {
  id: number
  versionNo: number
  status: QuestionStatus
  stem: string
  difficulty: number
  gradeMin: number
  gradeMax: number
  publishedAt?: string | null
  publishedBy?: number | null
  createdAt: string
  updatedAt: string
}

export interface QuestionQuery {
  page: number
  size: number
  keyword?: string
  subjectId?: number
  questionType?: QuestionType
  difficulty?: number
  grade?: number
  status?: QuestionStatus
  knowledgePointId?: number
}

export interface QuestionOptionPayload {
  optionKey: string
  optionContent: string
  sortOrder: number
}

export interface QuestionAnswerPayload {
  answerData: Record<string, unknown>
  referenceAnswer: string | null
  explanation: string | null
  scoringRubric: string | null
}

export interface QuestionCreatePayload {
  subjectId: number
  questionCode: string
  questionType: QuestionType
  stem: string
  difficulty: number | null
  gradeMin: number
  gradeMax: number
  knowledgePointIds: number[]
  options: QuestionOptionPayload[]
  answer: QuestionAnswerPayload
}

export interface QuestionUpdatePayload {
  stem: string
  difficulty: number | null
  gradeMin: number
  gradeMax: number
  knowledgePointIds: number[]
  options: QuestionOptionPayload[]
  answer: QuestionAnswerPayload
}


/* ============================ 作业管理与人工批改 ============================ */

export type HomeworkStatus = 'DRAFT' | 'PUBLISHED' | 'CLOSED'

export type SubmissionStatus = 'PENDING_SUBMIT' | 'PENDING_GRADE' | 'GRADED'

export interface HomeworkQuestionPayload {
  questionId: number
  score: number
}

export interface HomeworkCreatePayload {
  subjectId: number
  homeworkCode: string
  title: string
  description: string | null
  dueAt: string | null
  questions: HomeworkQuestionPayload[]
}

export interface HomeworkUpdatePayload {
  title: string
  description: string | null
  dueAt: string | null
  questions: HomeworkQuestionPayload[]
}

export interface HomeworkQuery {
  page: number
  size: number
  keyword?: string
  subjectId?: number
  status?: HomeworkStatus
}

export interface HomeworkListItem {
  id: number
  tenantId: number
  subjectId: number
  subjectName?: string | null
  homeworkCode: string
  title: string
  status: HomeworkStatus
  dueAt?: string | null
  totalScore: number
  questionCount: number
  submissionCount: number
  submittedCount: number
  gradedCount: number
  publishedAt?: string | null
  createdAt: string
  updatedAt: string
}

export interface HomeworkQuestionOption {
  id: number
  questionCode: string
  questionType: QuestionType
  stem: string
  difficulty?: number | null
  gradeMin?: number | null
  gradeMax?: number | null
  versionNo: number
}

export interface HomeworkQuestionDetail {
  questionId: number
  questionVersionId: number
  questionCode?: string | null
  questionType: QuestionType
  stem?: string | null
  difficulty?: number | null
  gradeMin?: number | null
  gradeMax?: number | null
  knowledgePoints: QuestionKnowledgePoint[]
  options: QuestionOption[]
  answer?: QuestionAnswer | null
  score: number
  sortOrder: number
}

export interface HomeworkDetail {
  id: number
  tenantId: number
  subjectId: number
  subjectName?: string | null
  homeworkCode: string
  title: string
  description?: string | null
  status: HomeworkStatus
  dueAt?: string | null
  totalScore: number
  questionCount: number
  publishedAt?: string | null
  publishedBy?: number | null
  submissionCount: number
  pendingSubmitCount: number
  pendingGradeCount: number
  gradedCount: number
  questions: HomeworkQuestionDetail[]
  createdAt: string
  updatedAt: string
}

export interface HomeworkSubmissionListItem {
  id: number
  homeworkId: number
  studentId: number
  studentNo?: string | null
  studentName?: string | null
  status: SubmissionStatus
  submittedAt?: string | null
  gradedAt?: string | null
  gradedBy?: number | null
  totalScore?: number | null
  createdAt: string
  updatedAt: string
}

export interface HomeworkSubmissionAnswer {
  id?: number | null
  questionId: number
  questionVersionId: number
  questionCode?: string | null
  questionType: QuestionType
  stem?: string | null
  difficulty?: number | null
  gradeMin?: number | null
  gradeMax?: number | null
  knowledgePoints: QuestionKnowledgePoint[]
  options: QuestionOption[]
  answer?: QuestionAnswer | null
  maxScore: number
  sortOrder: number
  answerContent?: string | null
  score?: number | null
  comment?: string | null
}

export interface HomeworkSubmissionDetail {
  id: number
  homeworkId: number
  homeworkCode: string
  homeworkTitle: string
  subjectId: number
  subjectName?: string | null
  status: SubmissionStatus
  submittedAt?: string | null
  gradedAt?: string | null
  gradedBy?: number | null
  totalScore?: number | null
  homeworkTotalScore: number
  teacherComment?: string | null
  studentId: number
  studentNo?: string | null
  studentName?: string | null
  answers: HomeworkSubmissionAnswer[]
  createdAt: string
  updatedAt: string
}

export interface HomeworkSubmissionQuery {
  page: number
  size: number
  status?: SubmissionStatus
  studentKeyword?: string
}

export interface HomeworkAnswerGradePayload {
  questionId: number
  score: number
  comment: string | null
}

export interface HomeworkGradePayload {
  teacherComment: string | null
  answers: HomeworkAnswerGradePayload[]
}

/* ============================ 学生端作业 ============================ */

export interface StudentHomeworkQuery {
  page: number
  size: number
  status?: SubmissionStatus
}

export interface StudentHomeworkListItem {
  id: number
  homeworkCode: string
  title: string
  subjectId: number
  subjectName?: string | null
  status: HomeworkStatus
  dueAt?: string | null
  totalScore: number
  questionCount: number
  publishedAt?: string | null
  submissionId: number
  submissionStatus: SubmissionStatus
  submittedAt?: string | null
  gradedAt?: string | null
  myScore?: number | null
  teacherComment?: string | null
  canSubmit: boolean
}

export interface StudentHomeworkQuestion {
  questionId: number
  questionCode?: string | null
  questionType: QuestionType
  stem?: string | null
  difficulty?: number | null
  gradeMin?: number | null
  gradeMax?: number | null
  knowledgePoints: QuestionKnowledgePoint[]
  options: QuestionOption[]
  score: number
  sortOrder: number
}

export interface StudentSubmissionAnswer {
  questionId: number
  answerContent: string
  score?: number | null
  comment?: string | null
}

export interface StudentSubmission {
  id: number
  status: SubmissionStatus
  submittedAt?: string | null
  gradedAt?: string | null
  myScore?: number | null
  teacherComment?: string | null
  answers: StudentSubmissionAnswer[]
}

export interface StudentHomeworkDetail {
  id: number
  homeworkCode: string
  title: string
  description?: string | null
  subjectId: number
  subjectName?: string | null
  status: HomeworkStatus
  dueAt?: string | null
  totalScore: number
  questionCount: number
  publishedAt?: string | null
  submission: StudentSubmission
  questions: StudentHomeworkQuestion[]
}

export interface StudentHomeworkAnswerPayload {
  questionId: number
  answerContent: string
}

export interface StudentHomeworkSubmitPayload {
  answers: StudentHomeworkAnswerPayload[]
}

/* ============================ 错题本 ============================ */

export type MasteryStatus = 'UNMASTERED' | 'MASTERED'

export interface WrongQuestionQuery {
  page: number
  size: number
  subjectId?: number
  knowledgePointId?: number
  studentId?: number
  masteryStatus?: MasteryStatus
  keyword?: string
}

export interface WrongQuestionItem {
  id: number
  studentId: number
  studentName?: string | null
  subjectId: number
  subjectName?: string | null
  homeworkId: number
  homeworkTitle: string
  questionId: number
  questionVersionId: number
  questionType: QuestionType
  stem: string
  knowledgePoints: QuestionKnowledgePoint[]
  score: number
  fullScore: number
  masteryStatus: MasteryStatus
  gradedAt: string
}

export interface WrongQuestionDetail extends WrongQuestionItem {
  options: QuestionOption[]
  answerContent?: string | null
  comment?: string | null
}

export interface WrongQuestionReview {
  id: number
  note: string
  errorReason?: string | null
  masteryStatus: MasteryStatus
  reviewedAt: string
}

export interface WrongQuestionReviewPayload {
  requestId: string
  note: string
  errorReason: string | null
  masteryStatus: MasteryStatus
}
