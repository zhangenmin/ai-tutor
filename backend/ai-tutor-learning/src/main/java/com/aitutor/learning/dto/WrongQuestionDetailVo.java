package com.aitutor.learning.dto;

import com.aitutor.learning.entity.WrongQuestion;

import java.time.OffsetDateTime;
import java.util.List;

/** 错题历史视图，学生端与教师端均不包含参考答案或解析。 */
public record WrongQuestionDetailVo(
        Long id,
        Long studentId,
        String studentName,
        Long subjectId,
        String subjectName,
        Long homeworkId,
        String homeworkTitle,
        Long questionId,
        Long questionVersionId,
        String questionType,
        String stem,
        List<QuestionKnowledgePointVo> knowledgePoints,
        Integer score,
        Integer fullScore,
        String masteryStatus,
        OffsetDateTime gradedAt,
        List<QuestionOptionVo> options,
        String answerContent,
        String comment
) {
    public static WrongQuestionDetailVo from(WrongQuestion question, List<QuestionKnowledgePointVo> knowledgePoints, List<QuestionOptionVo> options) {
        return new WrongQuestionDetailVo(
                question.getId(),
                question.getStudentId(),
                question.getStudentName(),
                question.getSubjectId(),
                question.getSubjectName(),
                question.getHomeworkId(),
                question.getHomeworkTitle(),
                question.getQuestionId(),
                question.getQuestionVersionId(),
                question.getQuestionType(),
                question.getStem(),
                knowledgePoints,
                question.getScore(),
                question.getFullScore(),
                question.getMasteryStatus(),
                question.getGradedAt(),
                options,
                question.getAnswerContent(),
                question.getComment());
    }
}
