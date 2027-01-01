package com.aitutor.learning.service;

import com.aitutor.common.api.PageResponse;
import com.aitutor.common.api.ResultCode;
import com.aitutor.common.exception.BusinessException;
import com.aitutor.common.tenant.TenantContext;
import com.aitutor.learning.dto.QuestionAnswerRequest;
import com.aitutor.learning.dto.QuestionAnswerVo;
import com.aitutor.learning.dto.QuestionCreateRequest;
import com.aitutor.learning.dto.QuestionDetailVo;
import com.aitutor.learning.dto.QuestionKnowledgePointVo;
import com.aitutor.learning.dto.QuestionListVo;
import com.aitutor.learning.dto.QuestionOptionRequest;
import com.aitutor.learning.dto.QuestionOptionVo;
import com.aitutor.learning.dto.QuestionUpdateRequest;
import com.aitutor.learning.dto.QuestionVersionSummaryVo;
import com.aitutor.learning.entity.KnowledgePoint;
import com.aitutor.learning.entity.Question;
import com.aitutor.learning.entity.QuestionAnswer;
import com.aitutor.learning.entity.QuestionKnowledgePoint;
import com.aitutor.learning.entity.QuestionOption;
import com.aitutor.learning.entity.QuestionVersion;
import com.aitutor.learning.entity.Subject;
import com.aitutor.learning.mapper.KnowledgePointMapper;
import com.aitutor.learning.mapper.QuestionAnswerMapper;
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
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 教师端题库服务：题目 CRUD、版本与发布状态流转、答案隔离与删除保护。
 */
@Service
public class QuestionService {

    private static final long MAX_PAGE_SIZE = 100L;
    private static final int DEFAULT_DIFFICULTY = 2;
    private static final int MAX_OPTIONS = 8;
    private static final int MIN_OPTIONS = 2;
    private static final int MAX_OPTION_CONTENT_LENGTH = 5000;

    private final QuestionMapper questionMapper;
    private final QuestionVersionMapper questionVersionMapper;
    private final QuestionOptionMapper questionOptionMapper;
    private final QuestionAnswerMapper questionAnswerMapper;
    private final QuestionKnowledgePointMapper questionKnowledgePointMapper;
    private final SubjectMapper subjectMapper;
    private final KnowledgePointMapper knowledgePointMapper;
    private final ObjectProvider<QuestionReferenceGuard> referenceGuards;

    public QuestionService(QuestionMapper questionMapper,
                           QuestionVersionMapper questionVersionMapper,
                           QuestionOptionMapper questionOptionMapper,
                           QuestionAnswerMapper questionAnswerMapper,
                           QuestionKnowledgePointMapper questionKnowledgePointMapper,
                           SubjectMapper subjectMapper,
                           KnowledgePointMapper knowledgePointMapper,
                           ObjectProvider<QuestionReferenceGuard> referenceGuards) {
        this.questionMapper = questionMapper;
        this.questionVersionMapper = questionVersionMapper;
        this.questionOptionMapper = questionOptionMapper;
        this.questionAnswerMapper = questionAnswerMapper;
        this.questionKnowledgePointMapper = questionKnowledgePointMapper;
        this.subjectMapper = subjectMapper;
        this.knowledgePointMapper = knowledgePointMapper;
        this.referenceGuards = referenceGuards;
    }

    /* ============================ 查询 ============================ */

    @Transactional(readOnly = true)
    public PageResponse<QuestionListVo> page(long page, long size, String keyword, Long subjectId,
                                             String questionType, Integer difficulty, Integer grade,
                                             String status, Long knowledgePointId) {
        long current = Math.max(page, 1);
        long pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        String normalizedType = normalizeTypeFilter(questionType);
        String normalizedStatus = normalizeStatusFilter(status);
        validateDifficultyQuery(difficulty);
        validateGradeQuery(grade);
        String trimmedKeyword = trimToNull(keyword);

        Set<Long> candidateQuestionIds = resolveVersionFilteredQuestionIds(
                difficulty, grade, knowledgePointId);
        if (candidateQuestionIds != null && candidateQuestionIds.isEmpty()) {
            return PageResponse.of(List.of(), 0, current, pageSize);
        }

        LambdaQueryWrapper<Question> wrapper = Wrappers.<Question>lambdaQuery()
                .eq(subjectId != null, Question::getSubjectId, subjectId)
                .eq(normalizedType != null, Question::getQuestionType, normalizedType)
                .eq(normalizedStatus != null, Question::getStatus, normalizedStatus)
                .in(candidateQuestionIds != null, Question::getId, candidateQuestionIds);

        applyTeacherKeywordFilter(wrapper, trimmedKeyword);

        wrapper.orderByDesc(Question::getUpdatedAt)
                .orderByDesc(Question::getId);

        Page<Question> result = questionMapper.selectPage(Page.of(current, pageSize), wrapper);
        List<QuestionListVo> records = buildListVos(result.getRecords());
        return PageResponse.of(records, result.getTotal(), current, pageSize);
    }

    @Transactional(readOnly = true)
    public QuestionDetailVo getById(Long id) {
        Question question = requireQuestion(id);
        List<QuestionVersion> versions = loadVersions(question.getId());
        QuestionVersion current = latestVersion(versions);
        if (current == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "题目版本不存在");
        }
        return buildDetail(question, current, versions);
    }

    @Transactional(readOnly = true)
    public List<QuestionVersionSummaryVo> listVersions(Long id) {
        requireQuestion(id);
        return loadVersions(id, false).stream().map(QuestionVersionSummaryVo::from).toList();
    }

    @Transactional(readOnly = true)
    public QuestionDetailVo getVersion(Long id, Integer versionNo) {
        Question question = requireQuestion(id);
        List<QuestionVersion> versions = loadVersions(question.getId());
        QuestionVersion target = versions.stream()
                .filter(version -> version.getVersionNo().equals(versionNo))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ResultCode.NOT_FOUND, "题目版本不存在"));
        return buildDetail(question, target, versions);
    }

    /* ============================ 新增 / 更新 ============================ */

    @Transactional
    public QuestionDetailVo create(QuestionCreateRequest request) {
        Subject subject = requireSubject(request.subjectId());
        QuestionType type = QuestionType.fromCode(request.questionType())
                .orElseThrow(() -> new BusinessException(ResultCode.BAD_REQUEST,
                        "questionType: 题型不支持的取值"));
        String questionCode = request.questionCode().trim();
        ensureQuestionCodeUnique(questionCode, null);
        validateGradeRange(subject, request.gradeMin(), request.gradeMax());
        List<Long> knowledgePointIds = resolveKnowledgePoints(
                request.knowledgePointIds(), subject.getId());
        ValidatedContent content = validateContent(
                type, request.options(), request.answer());

        Question question = new Question();
        question.setSubjectId(subject.getId());
        question.setQuestionCode(questionCode);
        question.setQuestionType(type.name());
        question.setStatus(QuestionStatus.DRAFT.name());
        questionMapper.insert(question);

        QuestionVersion version = new QuestionVersion();
        version.setQuestionId(question.getId());
        version.setVersionNo(1);
        version.setStem(request.stem().trim());
        version.setDifficulty(request.difficulty() == null ? DEFAULT_DIFFICULTY : request.difficulty());
        version.setGradeMin(request.gradeMin());
        version.setGradeMax(request.gradeMax());
        version.setStatus(QuestionStatus.DRAFT.name());
        questionVersionMapper.insert(version);

        saveContent(question, version, knowledgePointIds, content);
        return getById(question.getId());
    }

    @Transactional
    public QuestionDetailVo update(Long id, QuestionUpdateRequest request) {
        Question question = requireQuestion(id);
        if (QuestionStatus.ARCHIVED.name().equals(question.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "已归档题目不可编辑");
        }
        Subject subject = requireSubject(question.getSubjectId());
        QuestionType type = QuestionType.fromCode(question.getQuestionType())
                .orElseThrow(() -> new BusinessException(ResultCode.BAD_REQUEST,
                        "questionType: 题型不支持的取值"));
        validateGradeRange(subject, request.gradeMin(), request.gradeMax());
        List<Long> knowledgePointIds = resolveKnowledgePoints(
                request.knowledgePointIds(), question.getSubjectId());
        ValidatedContent content = validateContent(
                type, request.options(), request.answer());

        List<QuestionVersion> versions = loadVersions(question.getId());
        QuestionVersion latest = latestVersion(versions);
        QuestionVersion target;
        boolean createNewVersion = latest == null
                || !QuestionStatus.DRAFT.name().equals(latest.getStatus());
        if (createNewVersion) {
            int nextVersionNo = versions.stream()
                    .mapToInt(QuestionVersion::getVersionNo)
                    .max()
                    .orElse(0) + 1;
            target = new QuestionVersion();
            target.setQuestionId(question.getId());
            target.setVersionNo(nextVersionNo);
            target.setStatus(QuestionStatus.DRAFT.name());
        } else {
            target = latest;
        }

        target.setStem(request.stem().trim());
        target.setDifficulty(request.difficulty() == null
                ? (target.getDifficulty() == null ? DEFAULT_DIFFICULTY : target.getDifficulty())
                : request.difficulty());
        target.setGradeMin(request.gradeMin());
        target.setGradeMax(request.gradeMax());

        if (createNewVersion) {
            questionVersionMapper.insert(target);
        } else {
            questionVersionMapper.updateById(target);
        }
        saveContent(question, target, knowledgePointIds, content);

        // 触发题目主体 updatedAt / updatedBy 更新
        questionMapper.updateById(question);
        return getById(question.getId());
    }

    /* ============================ 状态流转 ============================ */

    @Transactional
    public QuestionDetailVo publish(Long id) {
        Question question = requireQuestion(id);
        if (QuestionStatus.ARCHIVED.name().equals(question.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "已归档题目不可发布");
        }

        List<QuestionVersion> versions = loadVersions(question.getId());
        QuestionVersion latest = latestVersion(versions);
        if (latest == null || !QuestionStatus.DRAFT.name().equals(latest.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "当前没有待发布草稿");
        }
        validatePersistedVersion(question, latest);

        QuestionVersion previousPublished = versions.stream()
                .filter(version -> QuestionStatus.PUBLISHED.name().equals(version.getStatus())
                        && !version.getId().equals(latest.getId()))
                .findFirst()
                .orElse(null);
        if (previousPublished != null) {
            previousPublished.setStatus(QuestionStatus.ARCHIVED.name());
            questionVersionMapper.updateById(previousPublished);
        }

        latest.setStatus(QuestionStatus.PUBLISHED.name());
        latest.setPublishedAt(OffsetDateTime.now(ZoneOffset.UTC));
        latest.setPublishedBy(TenantContext.getUserId());
        questionVersionMapper.updateById(latest);

        question.setStatus(QuestionStatus.PUBLISHED.name());
        questionMapper.updateById(question);
        return getById(question.getId());
    }

    @Transactional
    public QuestionDetailVo archive(Long id) {
        Question question = requireQuestion(id);
        if (QuestionStatus.ARCHIVED.name().equals(question.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "已归档题目不可归档");
        }
        if (!QuestionStatus.PUBLISHED.name().equals(question.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "只有已发布题目可以归档");
        }

        List<QuestionVersion> versions = loadVersions(question.getId());
        for (QuestionVersion version : versions) {
            if (QuestionStatus.PUBLISHED.name().equals(version.getStatus())) {
                version.setStatus(QuestionStatus.ARCHIVED.name());
                questionVersionMapper.updateById(version);
            } else if (QuestionStatus.DRAFT.name().equals(version.getStatus())) {
                softDeleteVersionChildren(version.getId());
                questionVersionMapper.deleteById(version.getId());
            }
        }
        question.setStatus(QuestionStatus.ARCHIVED.name());
        questionMapper.updateById(question);
        return getById(question.getId());
    }

    @Transactional
    public void delete(Long id) {
        Question question = requireQuestion(id);
        Long tenantId = TenantContext.getRequiredTenantId();
        for (QuestionReferenceGuard guard : referenceGuards.orderedStream().toList()) {
            if (guard.countReferences(tenantId, question.getId()) > 0) {
                throw new BusinessException(ResultCode.CONFLICT,
                        "题目已被" + guard.referenceName() + "引用，无法删除");
            }
        }

        questionOptionMapper.delete(Wrappers.<QuestionOption>lambdaQuery()
                .eq(QuestionOption::getQuestionId, question.getId()));
        questionAnswerMapper.delete(Wrappers.<QuestionAnswer>lambdaQuery()
                .eq(QuestionAnswer::getQuestionId, question.getId()));
        questionKnowledgePointMapper.delete(Wrappers.<QuestionKnowledgePoint>lambdaQuery()
                .eq(QuestionKnowledgePoint::getQuestionId, question.getId()));
        questionVersionMapper.delete(Wrappers.<QuestionVersion>lambdaQuery()
                .eq(QuestionVersion::getQuestionId, question.getId()));
        int affected = questionMapper.deleteById(question.getId());
        if (affected == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "题目不存在或已被删除");
        }
    }

    /* ============================ 内容保存与校验 ============================ */

    private void saveContent(Question question, QuestionVersion version,
                             List<Long> knowledgePointIds, ValidatedContent content) {
        // 选项：草稿版本可反复编辑，采用逻辑删除后重建，保留历史行
        questionOptionMapper.delete(Wrappers.<QuestionOption>lambdaQuery()
                .eq(QuestionOption::getQuestionVersionId, version.getId()));
        for (QuestionOptionRequest option : content.options()) {
            QuestionOption entity = new QuestionOption();
            entity.setQuestionId(question.getId());
            entity.setQuestionVersionId(version.getId());
            entity.setOptionKey(option.optionKey());
            entity.setOptionContent(option.optionContent());
            entity.setSortOrder(option.sortOrder());
            questionOptionMapper.insert(entity);
        }

        // 答案：每个版本唯一，草稿编辑时原地更新
        QuestionAnswer existingAnswer = questionAnswerMapper.selectOne(
                Wrappers.<QuestionAnswer>lambdaQuery()
                        .eq(QuestionAnswer::getQuestionVersionId, version.getId()));
        if (existingAnswer == null) {
            QuestionAnswer answer = new QuestionAnswer();
            answer.setQuestionId(question.getId());
            answer.setQuestionVersionId(version.getId());
            answer.setAnswerData(content.answerData());
            answer.setReferenceAnswer(content.referenceAnswer());
            answer.setExplanation(content.explanation());
            answer.setScoringRubric(content.scoringRubric());
            questionAnswerMapper.insert(answer);
        } else {
            existingAnswer.setAnswerData(content.answerData());
            existingAnswer.setReferenceAnswer(content.referenceAnswer());
            existingAnswer.setExplanation(content.explanation());
            existingAnswer.setScoringRubric(content.scoringRubric());
            questionAnswerMapper.updateById(existingAnswer);
        }

        // 知识点关联：版本级多对多，逻辑删除旧关联后重建
        questionKnowledgePointMapper.delete(Wrappers.<QuestionKnowledgePoint>lambdaQuery()
                .eq(QuestionKnowledgePoint::getQuestionVersionId, version.getId()));
        for (Long knowledgePointId : knowledgePointIds) {
            QuestionKnowledgePoint association = new QuestionKnowledgePoint();
            association.setSubjectId(question.getSubjectId());
            association.setQuestionId(question.getId());
            association.setQuestionVersionId(version.getId());
            association.setKnowledgePointId(knowledgePointId);
            questionKnowledgePointMapper.insert(association);
        }
    }

    private void validatePersistedVersion(Question question, QuestionVersion version) {
        Subject subject = requireSubject(question.getSubjectId());
        validateGradeRange(subject, version.getGradeMin(), version.getGradeMax());
        QuestionType type = QuestionType.fromCode(question.getQuestionType())
                .orElseThrow(() -> new BusinessException(ResultCode.BAD_REQUEST,
                        "questionType: 题型不支持的取值"));
        List<QuestionOptionRequest> options = questionOptionMapper.selectList(
                        Wrappers.<QuestionOption>lambdaQuery()
                                .eq(QuestionOption::getQuestionVersionId, version.getId())
                                .orderByAsc(QuestionOption::getSortOrder)
                                .orderByAsc(QuestionOption::getId))
                .stream()
                .map(option -> new QuestionOptionRequest(
                        option.getOptionKey(), option.getOptionContent(), option.getSortOrder()))
                .toList();
        QuestionAnswer answer = questionAnswerMapper.selectOne(
                Wrappers.<QuestionAnswer>lambdaQuery()
                        .eq(QuestionAnswer::getQuestionVersionId, version.getId()));
        if (answer == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "answer: 答案不能为空");
        }
        QuestionAnswerRequest answerRequest = new QuestionAnswerRequest(
                answer.getAnswerData(),
                answer.getReferenceAnswer(),
                answer.getExplanation(),
                answer.getScoringRubric());
        validateContent(type, options, answerRequest);
    }

    private ValidatedContent validateContent(QuestionType type,
                                             List<QuestionOptionRequest> optionsInput,
                                             QuestionAnswerRequest answerInput) {
        List<QuestionOptionRequest> options = validateOptions(type, optionsInput);
        AnswerPayload answer = validateAnswer(type, options, answerInput);
        return new ValidatedContent(options, answer.answerData(), answer.referenceAnswer(),
                answer.explanation(), answer.scoringRubric());
    }

    private List<QuestionOptionRequest> validateOptions(QuestionType type,
                                                        List<QuestionOptionRequest> optionsInput) {
        if (!type.isChoice()) {
            if (optionsInput != null && !optionsInput.isEmpty()) {
                throw badRequest("options: 当前题型不能设置选项");
            }
            return List.of();
        }
        if (optionsInput == null || optionsInput.size() < MIN_OPTIONS
                || optionsInput.size() > MAX_OPTIONS) {
            throw badRequest("options: 选择题选项数量必须为 2-8 个");
        }

        Set<String> keys = new HashSet<>();
        List<QuestionOptionRequest> normalized = new ArrayList<>();
        for (QuestionOptionRequest option : optionsInput) {
            if (option == null) {
                throw badRequest("options: 选项不能为空");
            }
            String key = option.optionKey() == null ? "" : option.optionKey().trim();
            if (!key.matches("^[A-Z]$")) {
                throw badRequest("options: 选项 key 只能为大写字母 A-Z");
            }
            if (!keys.add(key)) {
                throw badRequest("options: 选项 key 不能重复");
            }
            String content = option.optionContent() == null ? "" : option.optionContent().trim();
            if (content.isEmpty()) {
                throw badRequest("options: 选项内容不能为空");
            }
            if (content.length() > MAX_OPTION_CONTENT_LENGTH) {
                throw badRequest("options: 选项内容长度不能超过 5000 个字符");
            }
            int sortOrder = option.sortOrder() == null ? 0 : option.sortOrder();
            if (sortOrder < 0) {
                throw badRequest("options: 排序值不能小于 0");
            }
            normalized.add(new QuestionOptionRequest(key, content, sortOrder));
        }
        normalized.sort(Comparator.comparing(QuestionOptionRequest::sortOrder)
                .thenComparing(QuestionOptionRequest::optionKey));
        return normalized;
    }

    private AnswerPayload validateAnswer(QuestionType type, List<QuestionOptionRequest> options,
                                         QuestionAnswerRequest request) {
        if (request == null) {
            throw badRequest("answer: 答案不能为空");
        }
        Map<String, Object> answerData = request.answerData();
        if (answerData == null || answerData.isEmpty()) {
            throw badRequest("answer.answerData: 答案数据不能为空");
        }

        String referenceAnswer = trimToNull(request.referenceAnswer());
        String explanation = trimToNull(request.explanation());
        String scoringRubric = trimToNull(request.scoringRubric());
        Map<String, Object> normalized = new LinkedHashMap<>();

        switch (type) {
            case SINGLE_CHOICE, MULTIPLE_CHOICE -> {
                List<String> keys = extractCorrectOptionKeys(answerData, options);
                if (type == QuestionType.SINGLE_CHOICE) {
                    if (keys.size() != 1) {
                        throw badRequest("正确答案数量不正确：单选题必须有且仅有 1 个正确选项");
                    }
                } else {
                    if (new HashSet<>(keys).size() != keys.size()) {
                        throw badRequest("answer.answerData.correctOptionKeys: 正确选项不能重复");
                    }
                    if (keys.size() < 2) {
                        throw badRequest("正确答案数量不正确：多选题至少需要 2 个正确选项");
                    }
                }
                List<String> orderedKeys = options.stream()
                        .map(QuestionOptionRequest::optionKey)
                        .filter(keys::contains)
                        .toList();
                normalized.put("correctOptionKeys", orderedKeys);
                if (referenceAnswer == null) {
                    referenceAnswer = String.join("、", orderedKeys);
                }
            }
            case TRUE_FALSE -> {
                Object value = answerData.get("value");
                if (!(value instanceof Boolean booleanValue)) {
                    throw badRequest("answer.answerData.value: 判断题答案必须为 true 或 false");
                }
                normalized.put("value", booleanValue);
                if (referenceAnswer == null) {
                    referenceAnswer = booleanValue ? "正确" : "错误";
                }
            }
            case FILL_BLANK -> {
                Object rawBlanks = answerData.get("blanks");
                if (!(rawBlanks instanceof List<?> blanks) || blanks.isEmpty()) {
                    throw badRequest("answer.answerData.blanks: 填空题至少需要一个空");
                }
                List<List<String>> normalizedBlanks = new ArrayList<>();
                for (Object blank : blanks) {
                    if (!(blank instanceof List<?> accepted) || accepted.isEmpty()) {
                        throw badRequest("answer.answerData.blanks: 每个空至少提供一个可接受答案");
                    }
                    List<String> values = new ArrayList<>();
                    for (Object item : accepted) {
                        if (!(item instanceof String text) || text.trim().isEmpty()) {
                            throw badRequest("answer.answerData.blanks: 每个空至少提供一个可接受答案");
                        }
                        values.add(text.trim());
                    }
                    normalizedBlanks.add(values);
                }
                normalized.put("blanks", normalizedBlanks);
                if (referenceAnswer == null) {
                    referenceAnswer = normalizedBlanks.stream()
                            .map(values -> String.join(" / ", values))
                            .collect(Collectors.joining("；"));
                }
            }
            case SHORT_ANSWER -> {
                if (referenceAnswer == null) {
                    throw badRequest("answer.referenceAnswer: 解答题必须填写参考答案");
                }
                Object rawScoringPoints = answerData.get("scoringPoints");
                if (rawScoringPoints != null) {
                    if (!(rawScoringPoints instanceof List<?> points)) {
                        throw badRequest("answer.answerData.scoringPoints: 评分要点必须为字符串列表");
                    }
                    List<String> normalizedPoints = new ArrayList<>();
                    for (Object point : points) {
                        if (!(point instanceof String text) || text.trim().isEmpty()) {
                            throw badRequest("answer.answerData.scoringPoints: 评分要点必须为字符串列表");
                        }
                        normalizedPoints.add(text.trim());
                    }
                    normalized.put("scoringPoints", normalizedPoints);
                }
                normalized.put("referenceAnswer", referenceAnswer);
            }
            default -> throw badRequest("questionType: 题型不支持的取值");
        }

        return new AnswerPayload(normalized, referenceAnswer, explanation, scoringRubric);
    }

    private List<String> extractCorrectOptionKeys(Map<String, Object> answerData,
                                                  List<QuestionOptionRequest> options) {
        Object rawKeys = answerData.get("correctOptionKeys");
        if (!(rawKeys instanceof List<?> rawList)) {
            throw badRequest("answer.answerData.correctOptionKeys: 正确选项格式不正确");
        }
        Set<String> optionKeys = options.stream()
                .map(QuestionOptionRequest::optionKey)
                .collect(Collectors.toSet());
        List<String> keys = new ArrayList<>();
        for (Object item : rawList) {
            if (!(item instanceof String text) || text.trim().isEmpty()) {
                throw badRequest("answer.answerData.correctOptionKeys: 正确选项格式不正确");
            }
            String key = text.trim();
            if (!optionKeys.contains(key)) {
                throw badRequest("answer.answerData.correctOptionKeys: 正确选项必须存在于选项中");
            }
            keys.add(key);
        }
        return keys;
    }

    /* ============================ 知识点与科目校验 ============================ */

    private List<Long> resolveKnowledgePoints(List<Long> knowledgePointIds, Long subjectId) {
        if (knowledgePointIds == null || knowledgePointIds.isEmpty()) {
            throw badRequest("knowledgePointIds: 知识点不能为空");
        }
        LinkedHashSet<Long> deduplicated = new LinkedHashSet<>();
        for (Long id : knowledgePointIds) {
            if (id == null) {
                throw badRequest("knowledgePointIds: 知识点 ID 不能为空");
            }
            deduplicated.add(id);
        }
        List<Long> ids = new ArrayList<>(deduplicated);
        List<KnowledgePoint> points = knowledgePointMapper.selectBatchIds(ids);
        if (points.size() != ids.size()) {
            throw new BusinessException(ResultCode.NOT_FOUND, "知识点不存在");
        }
        for (KnowledgePoint point : points) {
            if (!subjectId.equals(point.getSubjectId())) {
                throw badRequest("知识点不属于当前科目");
            }
        }
        return ids;
    }

    private Subject requireSubject(Long subjectId) {
        if (subjectId == null) {
            throw badRequest("所属科目不能为空");
        }
        Subject subject = subjectMapper.selectById(subjectId);
        if (subject == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "科目不存在");
        }
        return subject;
    }

    private Question requireQuestion(Long id) {
        Question question = questionMapper.selectById(id);
        if (question == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "题目不存在");
        }
        return question;
    }

    private void ensureQuestionCodeUnique(String questionCode, Long excludeId) {
        LambdaQueryWrapper<Question> wrapper = Wrappers.<Question>lambdaQuery()
                .eq(Question::getQuestionCode, questionCode)
                .ne(excludeId != null, Question::getId, excludeId);
        if (questionMapper.selectCount(wrapper) > 0) {
            throw new BusinessException(ResultCode.CONFLICT, "题目编码已存在：" + questionCode);
        }
    }

    private void validateGradeRange(Subject subject, Integer gradeMin, Integer gradeMax) {
        if (gradeMin > gradeMax) {
            throw badRequest("最低年级不能大于最高年级");
        }
        if (gradeMin < subject.getGradeMin() || gradeMax > subject.getGradeMax()) {
            throw badRequest("题目年级范围必须在所属科目范围内（"
                    + subject.getGradeMin() + "-" + subject.getGradeMax() + "）");
        }
    }

    /* ============================ 列表与详情组装 ============================ */

    private void applyTeacherKeywordFilter(LambdaQueryWrapper<Question> wrapper, String keyword) {
        if (keyword == null) {
            return;
        }
        Set<Long> stemMatchedQuestionIds = questionVersionMapper.selectList(
                        Wrappers.<QuestionVersion>lambdaQuery()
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

    private Set<Long> resolveVersionFilteredQuestionIds(Integer difficulty, Integer grade,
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
                .in(versionIds != null, QuestionVersion::getId, versionIds)
                .eq(difficulty != null, QuestionVersion::getDifficulty, difficulty)
                .le(grade != null, QuestionVersion::getGradeMin, grade)
                .ge(grade != null, QuestionVersion::getGradeMax, grade);
        return questionVersionMapper.selectList(wrapper).stream()
                .map(QuestionVersion::getQuestionId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private List<QuestionListVo> buildListVos(List<Question> questions) {
        if (questions.isEmpty()) {
            return List.of();
        }
        List<Long> questionIds = questions.stream().map(Question::getId).toList();
        Map<Long, Subject> subjects = loadSubjects(questions.stream()
                .map(Question::getSubjectId)
                .collect(Collectors.toSet()));
        Map<Long, List<QuestionVersion>> versionsByQuestion = questionVersionMapper.selectList(
                        Wrappers.<QuestionVersion>lambdaQuery()
                                .in(QuestionVersion::getQuestionId, questionIds)
                                .orderByAsc(QuestionVersion::getVersionNo)
                                .orderByAsc(QuestionVersion::getId))
                .stream()
                .collect(Collectors.groupingBy(QuestionVersion::getQuestionId,
                        LinkedHashMap::new, Collectors.toList()));

        List<QuestionKnowledgePoint> allAssociations = questionKnowledgePointMapper.selectList(
                Wrappers.<QuestionKnowledgePoint>lambdaQuery()
                        .in(QuestionKnowledgePoint::getQuestionId, questionIds)
                        .orderByAsc(QuestionKnowledgePoint::getId));
        Map<Long, KnowledgePoint> points = loadKnowledgePoints(allAssociations.stream()
                .map(QuestionKnowledgePoint::getKnowledgePointId)
                .collect(Collectors.toSet()));
        Map<Long, List<QuestionKnowledgePointVo>> pointsByVersion = new HashMap<>();
        for (QuestionKnowledgePoint association : allAssociations) {
            KnowledgePoint point = points.get(association.getKnowledgePointId());
            if (point == null) {
                continue;
            }
            pointsByVersion.computeIfAbsent(association.getQuestionVersionId(), key -> new ArrayList<>())
                    .add(new QuestionKnowledgePointVo(
                            point.getId(), point.getPointCode(), point.getPointName()));
        }

        List<QuestionListVo> result = new ArrayList<>();
        for (Question question : questions) {
            List<QuestionVersion> versions = versionsByQuestion.getOrDefault(question.getId(), List.of());
            QuestionVersion latest = latestVersion(versions);
            Subject subject = subjects.get(question.getSubjectId());
            QuestionVersion published = versions.stream()
                    .filter(version -> QuestionStatus.PUBLISHED.name().equals(version.getStatus()))
                    .reduce((first, second) -> second)
                    .orElse(null);
            boolean hasDraft = versions.stream()
                    .anyMatch(version -> QuestionStatus.DRAFT.name().equals(version.getStatus()));
            result.add(new QuestionListVo(
                    question.getId(),
                    question.getTenantId(),
                    question.getSubjectId(),
                    subject == null ? null : subject.getSubjectName(),
                    question.getQuestionCode(),
                    question.getQuestionType(),
                    question.getStatus(),
                    latest == null ? null : latest.getVersionNo(),
                    latest == null ? null : latest.getStatus(),
                    published == null ? null : published.getVersionNo(),
                    hasDraft,
                    latest == null ? null : latest.getStem(),
                    latest == null ? null : latest.getDifficulty(),
                    latest == null ? null : latest.getGradeMin(),
                    latest == null ? null : latest.getGradeMax(),
                    latest == null ? List.of() : pointsByVersion.getOrDefault(latest.getId(), List.of()),
                    question.getCreatedAt(),
                    question.getUpdatedAt()));
        }
        return result;
    }

    private QuestionDetailVo buildDetail(Question question, QuestionVersion version,
                                         List<QuestionVersion> allVersions) {
        Subject subject = subjectMapper.selectById(question.getSubjectId());
        List<QuestionOption> options = questionOptionMapper.selectList(
                Wrappers.<QuestionOption>lambdaQuery()
                        .eq(QuestionOption::getQuestionVersionId, version.getId())
                        .orderByAsc(QuestionOption::getSortOrder)
                        .orderByAsc(QuestionOption::getId));
        QuestionAnswer answer = questionAnswerMapper.selectOne(
                Wrappers.<QuestionAnswer>lambdaQuery()
                        .eq(QuestionAnswer::getQuestionVersionId, version.getId()));
        List<QuestionKnowledgePoint> associations = questionKnowledgePointMapper.selectList(
                Wrappers.<QuestionKnowledgePoint>lambdaQuery()
                        .eq(QuestionKnowledgePoint::getQuestionVersionId, version.getId())
                        .orderByAsc(QuestionKnowledgePoint::getId));
        Map<Long, KnowledgePoint> points = loadKnowledgePoints(associations.stream()
                .map(QuestionKnowledgePoint::getKnowledgePointId)
                .collect(Collectors.toSet()));

        List<Long> knowledgePointIds = new ArrayList<>();
        List<QuestionKnowledgePointVo> knowledgePoints = new ArrayList<>();
        for (QuestionKnowledgePoint association : associations) {
            KnowledgePoint point = points.get(association.getKnowledgePointId());
            if (point == null) {
                continue;
            }
            knowledgePointIds.add(point.getId());
            knowledgePoints.add(new QuestionKnowledgePointVo(
                    point.getId(), point.getPointCode(), point.getPointName()));
        }

        QuestionVersion published = allVersions.stream()
                .filter(item -> QuestionStatus.PUBLISHED.name().equals(item.getStatus()))
                .findFirst()
                .orElse(null);
        QuestionVersion latest = latestVersion(allVersions);
        boolean hasDraft = allVersions.stream()
                .anyMatch(item -> QuestionStatus.DRAFT.name().equals(item.getStatus()));

        return new QuestionDetailVo(
                question.getId(),
                question.getTenantId(),
                question.getSubjectId(),
                subject == null ? null : subject.getSubjectName(),
                question.getQuestionCode(),
                question.getQuestionType(),
                question.getStatus(),
                version.getId(),
                version.getVersionNo(),
                version.getStatus(),
                version.getStem(),
                version.getDifficulty(),
                version.getGradeMin(),
                version.getGradeMax(),
                knowledgePointIds,
                knowledgePoints,
                options.stream().map(QuestionOptionVo::from).toList(),
                QuestionAnswerVo.from(answer),
                published == null ? null : published.getVersionNo(),
                latest == null ? null : latest.getVersionNo(),
                hasDraft,
                version.getPublishedAt(),
                question.getCreatedAt(),
                question.getUpdatedAt());
    }

    private Map<Long, Subject> loadSubjects(Set<Long> subjectIds) {
        if (subjectIds.isEmpty()) {
            return Map.of();
        }
        return subjectMapper.selectBatchIds(subjectIds).stream()
                .collect(Collectors.toMap(Subject::getId, Function.identity()));
    }

    private Map<Long, KnowledgePoint> loadKnowledgePoints(Set<Long> pointIds) {
        if (pointIds.isEmpty()) {
            return Map.of();
        }
        return knowledgePointMapper.selectBatchIds(pointIds).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, Function.identity()));
    }

    /* ============================ 通用辅助 ============================ */

    private List<QuestionVersion> loadVersions(Long questionId) {
        return loadVersions(questionId, true);
    }

    private List<QuestionVersion> loadVersions(Long questionId, boolean ascending) {
        LambdaQueryWrapper<QuestionVersion> wrapper = Wrappers.<QuestionVersion>lambdaQuery()
                .eq(QuestionVersion::getQuestionId, questionId);
        if (ascending) {
            wrapper.orderByAsc(QuestionVersion::getVersionNo)
                    .orderByAsc(QuestionVersion::getId);
        } else {
            wrapper.orderByDesc(QuestionVersion::getVersionNo)
                    .orderByDesc(QuestionVersion::getId);
        }
        return questionVersionMapper.selectList(wrapper);
    }

    private QuestionVersion latestVersion(List<QuestionVersion> versions) {
        if (versions == null || versions.isEmpty()) {
            return null;
        }
        return versions.stream()
                .max(Comparator.comparing(QuestionVersion::getVersionNo)
                        .thenComparing(QuestionVersion::getId))
                .orElse(null);
    }

    private void softDeleteVersionChildren(Long versionId) {
        questionOptionMapper.delete(Wrappers.<QuestionOption>lambdaQuery()
                .eq(QuestionOption::getQuestionVersionId, versionId));
        questionAnswerMapper.delete(Wrappers.<QuestionAnswer>lambdaQuery()
                .eq(QuestionAnswer::getQuestionVersionId, versionId));
        questionKnowledgePointMapper.delete(Wrappers.<QuestionKnowledgePoint>lambdaQuery()
                .eq(QuestionKnowledgePoint::getQuestionVersionId, versionId));
    }

    private String normalizeTypeFilter(String questionType) {
        if (!StringUtils.hasText(questionType)) {
            return null;
        }
        return QuestionType.fromCode(questionType)
                .map(Enum::name)
                .orElseThrow(() -> badRequest("题型参数不支持的取值"));
    }

    private String normalizeStatusFilter(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String normalized = status.trim();
        if (!QuestionStatus.isValid(normalized)) {
            throw badRequest("状态取值只能为 DRAFT/PUBLISHED/ARCHIVED");
        }
        return normalized;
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

    private record AnswerPayload(Map<String, Object> answerData, String referenceAnswer,
                                 String explanation, String scoringRubric) {
    }

    private record ValidatedContent(List<QuestionOptionRequest> options, Map<String, Object> answerData,
                                    String referenceAnswer, String explanation, String scoringRubric) {
    }
}
