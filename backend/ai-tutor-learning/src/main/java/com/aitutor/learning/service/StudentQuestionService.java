package com.aitutor.learning.service;

import com.aitutor.common.api.PageResponse;
import com.aitutor.common.api.ResultCode;
import com.aitutor.common.exception.BusinessException;
import com.aitutor.learning.dto.QuestionKnowledgePointVo;
import com.aitutor.learning.dto.QuestionOptionVo;
import com.aitutor.learning.dto.StudentQuestionVo;
import com.aitutor.learning.entity.KnowledgePoint;
import com.aitutor.learning.entity.Question;
import com.aitutor.learning.entity.QuestionKnowledgePoint;
import com.aitutor.learning.entity.QuestionOption;
import com.aitutor.learning.entity.QuestionVersion;
import com.aitutor.learning.entity.Subject;
import com.aitutor.learning.mapper.KnowledgePointMapper;
import com.aitutor.learning.mapper.QuestionKnowledgePointMapper;
import com.aitutor.learning.mapper.QuestionMapper;
import com.aitutor.learning.mapper.QuestionOptionMapper;
import com.aitutor.learning.mapper.QuestionVersionMapper;
import com.aitutor.learning.mapper.SubjectMapper;
import com.aitutor.learning.model.QuestionStatus;
import com.aitutor.learning.model.QuestionType;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 学生端题库只读服务。
 * <p>安全边界：
 * <ul>
 *     <li>不注入 {@code QuestionAnswerMapper}，从数据访问层保证不读取答案与解析表；</li>
 *     <li>仅返回当前租户中题目状态与版本状态均为 {@code PUBLISHED} 的当前生效版本；</li>
 *     <li>响应 DTO 不包含 answerData、referenceAnswer、explanation、scoringRubric 等字段。</li>
 * </ul>
 */
@Service
public class StudentQuestionService {

    private static final long MAX_PAGE_SIZE = 100L;

    private final QuestionMapper questionMapper;
    private final QuestionVersionMapper questionVersionMapper;
    private final QuestionOptionMapper questionOptionMapper;
    private final QuestionKnowledgePointMapper questionKnowledgePointMapper;
    private final SubjectMapper subjectMapper;
    private final KnowledgePointMapper knowledgePointMapper;

    public StudentQuestionService(QuestionMapper questionMapper,
                                  QuestionVersionMapper questionVersionMapper,
                                  QuestionOptionMapper questionOptionMapper,
                                  QuestionKnowledgePointMapper questionKnowledgePointMapper,
                                  SubjectMapper subjectMapper,
                                  KnowledgePointMapper knowledgePointMapper) {
        this.questionMapper = questionMapper;
        this.questionVersionMapper = questionVersionMapper;
        this.questionOptionMapper = questionOptionMapper;
        this.questionKnowledgePointMapper = questionKnowledgePointMapper;
        this.subjectMapper = subjectMapper;
        this.knowledgePointMapper = knowledgePointMapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<StudentQuestionVo> page(long page, long size, String keyword, Long subjectId,
                                                String questionType, Integer difficulty, Integer grade,
                                                Long knowledgePointId) {
        long current = Math.max(page, 1);
        long pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        String normalizedType = normalizeTypeFilter(questionType);
        validateDifficultyQuery(difficulty);
        validateGradeQuery(grade);
        String trimmedKeyword = trimToNull(keyword);

        Set<Long> candidateQuestionIds = resolvePublishedVersionQuestionIds(
                difficulty, grade, knowledgePointId);
        if (candidateQuestionIds != null && candidateQuestionIds.isEmpty()) {
            return PageResponse.of(List.of(), 0, current, pageSize);
        }

        LambdaQueryWrapper<Question> wrapper = Wrappers.<Question>lambdaQuery()
                .eq(Question::getStatus, QuestionStatus.PUBLISHED.name())
                .eq(subjectId != null, Question::getSubjectId, subjectId)
                .eq(normalizedType != null, Question::getQuestionType, normalizedType)
                .in(candidateQuestionIds != null, Question::getId, candidateQuestionIds);

        applyStudentKeywordFilter(wrapper, trimmedKeyword);

        wrapper.orderByDesc(Question::getUpdatedAt)
                .orderByDesc(Question::getId);

        Page<Question> result = questionMapper.selectPage(Page.of(current, pageSize), wrapper);
        List<StudentQuestionVo> records = buildStudentVos(result.getRecords());
        return PageResponse.of(records, result.getTotal(), current, pageSize);
    }

    @Transactional(readOnly = true)
    public StudentQuestionVo getById(Long id) {
        Question question = questionMapper.selectById(id);
        if (question == null || !QuestionStatus.PUBLISHED.name().equals(question.getStatus())) {
            throw new BusinessException(ResultCode.NOT_FOUND, "题目不存在");
        }
        QuestionVersion version = findPublishedVersion(question.getId());
        if (version == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "题目不存在");
        }
        Map<Long, List<QuestionKnowledgePointVo>> points = loadKnowledgePoints(List.of(version.getId()));
        Map<Long, List<QuestionOptionVo>> options = loadOptions(List.of(version.getId()));
        return buildStudentVo(question, version,
                subjectMapper.selectById(question.getSubjectId()), points, options);
    }

    private void applyStudentKeywordFilter(LambdaQueryWrapper<Question> wrapper, String keyword) {
        if (keyword == null) {
            return;
        }
        Set<Long> stemMatchedQuestionIds = questionVersionMapper.selectList(
                        Wrappers.<QuestionVersion>lambdaQuery()
                                .eq(QuestionVersion::getStatus, QuestionStatus.PUBLISHED.name())
                                .like(QuestionVersion::getStem, keyword))
                .stream()
                .map(QuestionVersion::getQuestionId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        wrapper.and(w -> {
            w.like(Question::getQuestionCode, keyword);
            if (!stemMatchedQuestionIds.isEmpty()) {
                w.or().in(Question::getId, stemMatchedQuestionIds);
            }
        });
    }

    private Set<Long> resolvePublishedVersionQuestionIds(Integer difficulty, Integer grade,
                                                         Long knowledgePointId) {
        if (difficulty == null && grade == null && knowledgePointId == null) {
            return null;
        }
        Set<Long> versionIds = null;
        if (knowledgePointId != null) {
            List<QuestionKnowledgePoint> associations = questionKnowledgePointMapper.selectList(
                    Wrappers.<QuestionKnowledgePoint>lambdaQuery()
                            .eq(QuestionKnowledgePoint::getKnowledgePointId, knowledgePointId)
                            .select(QuestionKnowledgePoint::getQuestionVersionId));
            versionIds = associations.stream()
                    .map(QuestionKnowledgePoint::getQuestionVersionId)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            if (versionIds.isEmpty()) {
                return Set.of();
            }
        }
        LambdaQueryWrapper<QuestionVersion> wrapper = Wrappers.<QuestionVersion>lambdaQuery()
                .eq(QuestionVersion::getStatus, QuestionStatus.PUBLISHED.name())
                .in(versionIds != null, QuestionVersion::getId, versionIds)
                .eq(difficulty != null, QuestionVersion::getDifficulty, difficulty)
                .le(grade != null, QuestionVersion::getGradeMin, grade)
                .ge(grade != null, QuestionVersion::getGradeMax, grade);
        return questionVersionMapper.selectList(wrapper).stream()
                .map(QuestionVersion::getQuestionId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private List<StudentQuestionVo> buildStudentVos(List<Question> questions) {
        if (questions.isEmpty()) {
            return List.of();
        }
        List<Long> questionIds = questions.stream().map(Question::getId).toList();
        Map<Long, QuestionVersion> publishedByQuestion = questionVersionMapper.selectList(
                        Wrappers.<QuestionVersion>lambdaQuery()
                                .eq(QuestionVersion::getStatus, QuestionStatus.PUBLISHED.name())
                                .in(QuestionVersion::getQuestionId, questionIds))
                .stream()
                .collect(Collectors.toMap(QuestionVersion::getQuestionId, Function.identity(),
                        (first, second) -> first));

        List<Long> versionIds = publishedByQuestion.values().stream()
                .map(QuestionVersion::getId)
                .toList();
        Map<Long, List<QuestionKnowledgePointVo>> pointsByVersion = loadKnowledgePoints(versionIds);
        Map<Long, List<QuestionOptionVo>> optionsByVersion = loadOptions(versionIds);
        Map<Long, Subject> subjects = loadSubjects(questions.stream()
                .map(Question::getSubjectId)
                .collect(Collectors.toSet()));

        List<StudentQuestionVo> result = new ArrayList<>();
        for (Question question : questions) {
            QuestionVersion version = publishedByQuestion.get(question.getId());
            if (version == null) {
                continue;
            }
            result.add(buildStudentVo(question, version, subjects.get(question.getSubjectId()),
                    pointsByVersion, optionsByVersion));
        }
        return result;
    }

    private StudentQuestionVo buildStudentVo(Question question, QuestionVersion version, Subject subject,
                                             Map<Long, List<QuestionKnowledgePointVo>> pointsByVersion,
                                             Map<Long, List<QuestionOptionVo>> optionsByVersion) {
        return new StudentQuestionVo(
                question.getId(),
                question.getQuestionCode(),
                question.getQuestionType(),
                version.getStem(),
                version.getDifficulty(),
                version.getGradeMin(),
                version.getGradeMax(),
                question.getSubjectId(),
                subject == null ? null : subject.getSubjectName(),
                pointsByVersion.getOrDefault(version.getId(), List.of()),
                optionsByVersion.getOrDefault(version.getId(), List.of()),
                version.getVersionNo());
    }

    private QuestionVersion findPublishedVersion(Long questionId) {
        return questionVersionMapper.selectOne(Wrappers.<QuestionVersion>lambdaQuery()
                .eq(QuestionVersion::getQuestionId, questionId)
                .eq(QuestionVersion::getStatus, QuestionStatus.PUBLISHED.name()));
    }

    private Map<Long, List<QuestionKnowledgePointVo>> loadKnowledgePoints(List<Long> versionIds) {
        if (versionIds.isEmpty()) {
            return Map.of();
        }
        List<QuestionKnowledgePoint> associations = questionKnowledgePointMapper.selectList(
                Wrappers.<QuestionKnowledgePoint>lambdaQuery()
                        .in(QuestionKnowledgePoint::getQuestionVersionId, versionIds)
                        .orderByAsc(QuestionKnowledgePoint::getId));
        Set<Long> pointIds = associations.stream()
                .map(QuestionKnowledgePoint::getKnowledgePointId)
                .collect(Collectors.toSet());
        Map<Long, KnowledgePoint> points = pointIds.isEmpty()
                ? Map.of()
                : knowledgePointMapper.selectBatchIds(pointIds).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, Function.identity()));
        Map<Long, List<QuestionKnowledgePointVo>> result = new LinkedHashMap<>();
        for (QuestionKnowledgePoint association : associations) {
            KnowledgePoint point = points.get(association.getKnowledgePointId());
            if (point == null) {
                continue;
            }
            result.computeIfAbsent(association.getQuestionVersionId(), key -> new ArrayList<>())
                    .add(new QuestionKnowledgePointVo(
                            point.getId(), point.getPointCode(), point.getPointName()));
        }
        return result;
    }

    private Map<Long, List<QuestionOptionVo>> loadOptions(List<Long> versionIds) {
        if (versionIds.isEmpty()) {
            return Map.of();
        }
        return questionOptionMapper.selectList(Wrappers.<QuestionOption>lambdaQuery()
                        .in(QuestionOption::getQuestionVersionId, versionIds)
                        .orderByAsc(QuestionOption::getSortOrder)
                        .orderByAsc(QuestionOption::getId))
                .stream()
                .collect(Collectors.groupingBy(QuestionOption::getQuestionVersionId,
                        LinkedHashMap::new,
                        Collectors.mapping(QuestionOptionVo::from, Collectors.toList())));
    }

    private Map<Long, Subject> loadSubjects(Set<Long> subjectIds) {
        if (subjectIds.isEmpty()) {
            return Map.of();
        }
        return subjectMapper.selectBatchIds(subjectIds).stream()
                .collect(Collectors.toMap(Subject::getId, Function.identity()));
    }

    private String normalizeTypeFilter(String questionType) {
        if (!StringUtils.hasText(questionType)) {
            return null;
        }
        return QuestionType.fromCode(questionType)
                .map(Enum::name)
                .orElseThrow(() -> badRequest("题型参数不支持的取值"));
    }

    private void validateDifficultyQuery(Integer difficulty) {
        if (difficulty != null && (difficulty < 1 || difficulty > 5)) {
            throw badRequest("难度取值只能为 1-5");
        }
    }

    private void validateGradeQuery(Integer grade) {
        if (grade != null && (grade < 1 || grade > 12)) {
            throw badRequest("年级取值只能为 1-12");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private BusinessException badRequest(String message) {
        return new BusinessException(ResultCode.BAD_REQUEST, message);
    }
}
