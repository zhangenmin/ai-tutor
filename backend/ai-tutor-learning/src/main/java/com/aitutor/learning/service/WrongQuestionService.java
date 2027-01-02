package com.aitutor.learning.service;

import com.aitutor.common.api.PageResponse;
import com.aitutor.common.api.ResultCode;
import com.aitutor.common.exception.BusinessException;
import com.aitutor.common.tenant.TenantContext;
import com.aitutor.learning.dto.QuestionKnowledgePointVo;
import com.aitutor.learning.dto.QuestionOptionVo;
import com.aitutor.learning.dto.WrongQuestionDetailVo;
import com.aitutor.learning.dto.WrongQuestionItemVo;
import com.aitutor.learning.dto.WrongQuestionMasteryRequest;
import com.aitutor.learning.dto.WrongQuestionReviewRequest;
import com.aitutor.learning.dto.WrongQuestionReviewVo;
import com.aitutor.learning.entity.KnowledgePoint;
import com.aitutor.learning.entity.QuestionOption;
import com.aitutor.learning.entity.WrongQuestion;
import com.aitutor.learning.entity.WrongQuestionReview;
import com.aitutor.learning.mapper.KnowledgePointMapper;
import com.aitutor.learning.mapper.QuestionOptionMapper;
import com.aitutor.learning.mapper.SubjectMapper;
import com.aitutor.learning.mapper.WrongQuestionMapper;
import com.aitutor.learning.mapper.WrongQuestionReviewMapper;
import com.aitutor.learning.model.MasteryStatus;
import com.aitutor.student.mapper.StudentMapper;
import com.aitutor.student.service.StudentService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 错题本查询、学生自评与复习。教师端只读。
 * 题目关联使用原作业锁定的版本，所有查询自动按登录租户过滤。
 */
@Service
public class WrongQuestionService {

    private final WrongQuestionMapper wrongQuestionMapper;
    private final WrongQuestionReviewMapper reviewMapper;
    private final QuestionOptionMapper optionMapper;
    private final ObjectMapper objectMapper;
    private final KnowledgePointMapper knowledgePointMapper;
    private final SubjectMapper subjectMapper;
    private final StudentMapper studentMapper;
    private final StudentService studentService;

    public WrongQuestionService(WrongQuestionMapper wrongQuestionMapper,
                                WrongQuestionReviewMapper reviewMapper,
                                QuestionOptionMapper optionMapper,
                                ObjectMapper objectMapper,
                                KnowledgePointMapper knowledgePointMapper,
                                SubjectMapper subjectMapper,
                                StudentMapper studentMapper,
                                StudentService studentService) {
        this.wrongQuestionMapper = wrongQuestionMapper;
        this.reviewMapper = reviewMapper;
        this.optionMapper = optionMapper;
        this.objectMapper = objectMapper;
        this.knowledgePointMapper = knowledgePointMapper;
        this.subjectMapper = subjectMapper;
        this.studentMapper = studentMapper;
        this.studentService = studentService;
    }

    @Transactional(readOnly = true)
    public PageResponse<WrongQuestionItemVo> pageMine(long page, long size, Long subjectId, Long knowledgePointId,
                                                      String masteryStatus, String keyword) {
        return page(page, size, studentService.resolveCurrentStudent().getId(), subjectId, knowledgePointId,
                masteryStatus, keyword);
    }

    @Transactional(readOnly = true)
    public PageResponse<WrongQuestionItemVo> pageForTeacher(long page, long size, Long studentId, Long subjectId,
                                                            Long knowledgePointId, String masteryStatus, String keyword) {
        if (studentId != null && studentMapper.selectById(studentId) == null
                && wrongQuestionMapper.selectCount(Wrappers.<WrongQuestion>lambdaQuery()
                .eq(WrongQuestion::getStudentId, studentId)) == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "学生不存在");
        }
        return page(page, size, studentId, subjectId, knowledgePointId, masteryStatus, keyword);
    }

    private PageResponse<WrongQuestionItemVo> page(long page, long size, Long studentId, Long subjectId,
                                                  Long knowledgePointId, String masteryStatus, String keyword) {
        if (subjectId != null && subjectMapper.selectById(subjectId) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "科目不存在");
        }
        if (knowledgePointId != null) {
            KnowledgePoint point = knowledgePointMapper.selectById(knowledgePointId);
            if (point == null) {
                throw new BusinessException(ResultCode.NOT_FOUND, "知识点不存在");
            }
            if (subjectId != null && !subjectId.equals(point.getSubjectId())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "知识点不属于所选科目");
            }
        }
        if (keyword != null && keyword.length() > 200) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "题干关键词长度不能超过 200 个字符");
        }
        String normalizedStatus = StringUtils.hasText(masteryStatus) ? masteryStatus.trim() : null;
        if (normalizedStatus != null) {
            validateMasteryStatus(normalizedStatus);
        }
        LambdaQueryWrapper<WrongQuestion> query = Wrappers.<WrongQuestion>lambdaQuery()
                .eq(studentId != null, WrongQuestion::getStudentId, studentId)
                .eq(subjectId != null, WrongQuestion::getSubjectId, subjectId)
                .eq(normalizedStatus != null, WrongQuestion::getMasteryStatus, normalizedStatus);
        if (StringUtils.hasText(keyword)) {
            query.like(WrongQuestion::getStem, keyword.trim());
        }
        if (knowledgePointId != null) {
            query.exists("""
                    SELECT 1 FROM question_knowledge_point qkp
                    WHERE qkp.tenant_id = {0} AND qkp.deleted = 0
                      AND qkp.question_version_id = wrong_question.question_version_id
                      AND qkp.knowledge_point_id = {1}
                    """, TenantContext.getRequiredTenantId(), knowledgePointId);
        }
        query.orderByDesc(WrongQuestion::getGradedAt).orderByDesc(WrongQuestion::getId);

        long current = Math.max(page, 1);
        long pageSize = Math.min(Math.max(size, 1), 100);
        Page<WrongQuestion> result = wrongQuestionMapper.selectPage(Page.of(current, pageSize), query);
        List<WrongQuestionItemVo> items = result.getRecords().stream()
                .map(question -> WrongQuestionItemVo.from(question, loadPoints(question)))
                .toList();
        return PageResponse.of(items, result.getTotal(), current, pageSize);
    }

    @Transactional(readOnly = true)
    public WrongQuestionDetailVo getMine(Long id) {
        return detail(requireQuestion(id, studentService.resolveCurrentStudent().getId(), false));
    }

    @Transactional(readOnly = true)
    public WrongQuestionDetailVo getForTeacher(Long id) {
        return detail(requireQuestion(id, null, false));
    }

    private WrongQuestionDetailVo detail(WrongQuestion question) {
        Long versionId = question.getQuestionVersionId();
        List<QuestionKnowledgePointVo> points = loadPoints(question);
        List<QuestionOptionVo> options = optionMapper.selectList(Wrappers.<QuestionOption>lambdaQuery()
                        .eq(QuestionOption::getQuestionVersionId, versionId)
                        .orderByAsc(QuestionOption::getSortOrder)
                        .orderByAsc(QuestionOption::getId))
                .stream().map(QuestionOptionVo::from).toList();
        return WrongQuestionDetailVo.from(question, points, options);
    }

    @Transactional(readOnly = true)
    public PageResponse<WrongQuestionReviewVo> pageMyReviews(Long id, long page, long size) {
        return reviews(requireQuestion(id, studentService.resolveCurrentStudent().getId(), false), page, size);
    }

    @Transactional(readOnly = true)
    public PageResponse<WrongQuestionReviewVo> pageReviewsForTeacher(Long id, long page, long size) {
        return reviews(requireQuestion(id, null, false), page, size);
    }

    private PageResponse<WrongQuestionReviewVo> reviews(WrongQuestion question, long page, long size) {
        long current = Math.max(page, 1);
        long pageSize = Math.min(Math.max(size, 1), 100);
        Page<WrongQuestionReview> result = reviewMapper.selectPage(Page.of(current, pageSize),
                Wrappers.<WrongQuestionReview>lambdaQuery()
                        .eq(WrongQuestionReview::getWrongQuestionId, question.getId())
                        .eq(WrongQuestionReview::getStudentId, question.getStudentId())
                        .orderByDesc(WrongQuestionReview::getReviewedAt)
                        .orderByDesc(WrongQuestionReview::getId));
        return PageResponse.of(result.getRecords().stream().map(WrongQuestionReviewVo::from).toList(),
                result.getTotal(), current, pageSize);
    }

    @Transactional
    public void updateMastery(Long id, WrongQuestionMasteryRequest request) {
        validateMasteryStatus(request.masteryStatus());
        WrongQuestion question = requireQuestion(id, studentService.resolveCurrentStudent().getId(), true);
        updateStatus(question, request.masteryStatus());
    }

    @Transactional
    public WrongQuestionReviewVo addReview(Long id, WrongQuestionReviewRequest request) {
        validateMasteryStatus(request.masteryStatus());
        WrongQuestion question = requireQuestion(id, studentService.resolveCurrentStudent().getId(), true);
        String requestId = UUID.fromString(request.requestId()).toString();
        WrongQuestionReview existing = reviewMapper.selectOne(Wrappers.<WrongQuestionReview>lambdaQuery()
                .eq(WrongQuestionReview::getWrongQuestionId, question.getId())
                .eq(WrongQuestionReview::getRequestId, requestId));
        if (existing != null) {
            if (!Objects.equals(existing.getNote(), request.note())
                    || !Objects.equals(existing.getErrorReason(), request.errorReason())
                    || !Objects.equals(existing.getMasteryStatus(), request.masteryStatus())) {
                throw new BusinessException(ResultCode.CONFLICT, "复习请求标识已被不同内容使用");
            }
            return WrongQuestionReviewVo.from(existing);
        }

        WrongQuestionReview review = new WrongQuestionReview();
        review.setWrongQuestionId(question.getId());
        review.setStudentId(question.getStudentId());
        review.setRequestId(requestId);
        review.setNote(request.note());
        review.setErrorReason(request.errorReason());
        review.setMasteryStatus(request.masteryStatus());
        // PostgreSQL timestamps retain microseconds. Return the same value on the first write and retries.
        review.setReviewedAt(OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS));
        reviewMapper.insert(review);
        updateStatus(question, request.masteryStatus());
        return WrongQuestionReviewVo.from(review);
    }

    private void updateStatus(WrongQuestion question, String masteryStatus) {
        if (!masteryStatus.equals(question.getMasteryStatus())) {
            question.setMasteryStatus(masteryStatus);
            wrongQuestionMapper.updateById(question);
        }
    }

    private WrongQuestion requireQuestion(Long id, Long studentId, boolean lock) {
        LambdaQueryWrapper<WrongQuestion> query = Wrappers.<WrongQuestion>lambdaQuery()
                .eq(WrongQuestion::getId, id)
                .eq(studentId != null, WrongQuestion::getStudentId, studentId);
        if (lock) {
            query.last("FOR UPDATE");
        }
        WrongQuestion question = wrongQuestionMapper.selectOne(query);
        if (question == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "错题不存在");
        }
        return question;
    }

    private List<QuestionKnowledgePointVo> loadPoints(WrongQuestion question) {
        try {
            return objectMapper.readValue(question.getKnowledgePoints(), new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "错题知识点快照无法读取");
        }
    }

    private void validateMasteryStatus(String value) {
        if (!MasteryStatus.MASTERED.name().equals(value) && !MasteryStatus.UNMASTERED.name().equals(value)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "掌握状态取值只能为 UNMASTERED/MASTERED");
        }
    }
}
