package com.aitutor.learning.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.OffsetDateTime;

@TableName("wrong_question")
public class WrongQuestion {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Long tenantId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Long studentId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private String studentName;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Long subjectId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private String subjectName;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Long homeworkId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private String homeworkTitle;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Long submissionId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Long submissionAnswerId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Long questionId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Long questionVersionId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private String questionType;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private String stem;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private String knowledgePoints;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private String answerContent;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Integer score;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Integer fullScore;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private String comment;

    private String masteryStatus;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private OffsetDateTime gradedAt;

    @TableField(fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    private Long createdBy;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updatedBy;

    @TableField(fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    @TableLogic
    @TableField(select = false)
    private Integer deleted;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }
    public Long getSubjectId() { return subjectId; }
    public void setSubjectId(Long subjectId) { this.subjectId = subjectId; }
    public String getSubjectName() { return subjectName; }
    public void setSubjectName(String subjectName) { this.subjectName = subjectName; }
    public Long getHomeworkId() { return homeworkId; }
    public void setHomeworkId(Long homeworkId) { this.homeworkId = homeworkId; }
    public String getHomeworkTitle() { return homeworkTitle; }
    public void setHomeworkTitle(String homeworkTitle) { this.homeworkTitle = homeworkTitle; }
    public Long getSubmissionId() { return submissionId; }
    public void setSubmissionId(Long submissionId) { this.submissionId = submissionId; }
    public Long getSubmissionAnswerId() { return submissionAnswerId; }
    public void setSubmissionAnswerId(Long submissionAnswerId) { this.submissionAnswerId = submissionAnswerId; }
    public Long getQuestionId() { return questionId; }
    public void setQuestionId(Long questionId) { this.questionId = questionId; }
    public Long getQuestionVersionId() { return questionVersionId; }
    public void setQuestionVersionId(Long questionVersionId) { this.questionVersionId = questionVersionId; }
    public String getQuestionType() { return questionType; }
    public void setQuestionType(String questionType) { this.questionType = questionType; }
    public String getStem() { return stem; }
    public void setStem(String stem) { this.stem = stem; }
    public String getKnowledgePoints() { return knowledgePoints; }
    public void setKnowledgePoints(String knowledgePoints) { this.knowledgePoints = knowledgePoints; }
    public String getAnswerContent() { return answerContent; }
    public void setAnswerContent(String answerContent) { this.answerContent = answerContent; }
    public Integer getScore() { return score; }
    public void setScore(Integer score) { this.score = score; }
    public Integer getFullScore() { return fullScore; }
    public void setFullScore(Integer fullScore) { this.fullScore = fullScore; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public String getMasteryStatus() { return masteryStatus; }
    public void setMasteryStatus(String masteryStatus) { this.masteryStatus = masteryStatus; }
    public OffsetDateTime getGradedAt() { return gradedAt; }
    public void setGradedAt(OffsetDateTime gradedAt) { this.gradedAt = gradedAt; }
    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
    public Long getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(Long updatedBy) { this.updatedBy = updatedBy; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
    public Integer getDeleted() { return deleted; }
    public void setDeleted(Integer deleted) { this.deleted = deleted; }
}
