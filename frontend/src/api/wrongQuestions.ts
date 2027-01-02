import { request } from './http'
import type {
  MasteryStatus,
  PageResponse,
  WrongQuestionDetail,
  WrongQuestionItem,
  WrongQuestionQuery,
  WrongQuestionReview,
  WrongQuestionReviewPayload,
} from '@/types/api'

const STUDENT_URL = '/student/wrong-questions'

function wrongQuestionsUrl(isStudent: boolean) {
  return isStudent ? STUDENT_URL : '/wrong-questions'
}

export function fetchWrongQuestions(isStudent: boolean, query: WrongQuestionQuery) {
  return request<PageResponse<WrongQuestionItem>>({
    url: wrongQuestionsUrl(isStudent),
    method: 'GET',
    params: { ...query, studentId: isStudent ? undefined : query.studentId },
  })
}

export function fetchWrongQuestion(isStudent: boolean, id: number) {
  return request<WrongQuestionDetail>({
    url: `${wrongQuestionsUrl(isStudent)}/${id}`,
    method: 'GET',
  })
}

export function fetchWrongQuestionReviews(isStudent: boolean, id: number, page: number, size: number) {
  return request<PageResponse<WrongQuestionReview>>({
    url: `${wrongQuestionsUrl(isStudent)}/${id}/reviews`,
    method: 'GET',
    params: { page, size },
  })
}

export function updateWrongQuestionMastery(id: number, masteryStatus: MasteryStatus) {
  return request<void>({
    url: `${STUDENT_URL}/${id}/mastery`,
    method: 'PATCH',
    data: { masteryStatus },
  })
}

export function addWrongQuestionReview(id: number, payload: WrongQuestionReviewPayload) {
  return request<WrongQuestionReview>({
    url: `${STUDENT_URL}/${id}/reviews`,
    method: 'POST',
    data: payload,
  })
}
