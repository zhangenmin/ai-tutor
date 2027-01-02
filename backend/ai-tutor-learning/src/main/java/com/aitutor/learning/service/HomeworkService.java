package com.aitutor.learning.service;

import com.aitutor.common.api.PageResponse;
import com.aitutor.common.api.ResultCode;
import com.aitutor.common.exception.BusinessException;
import com.aitutor.common.tenant.TenantContext;
import com.aitutor.learning.dto.HomeworkAnswerGradeRequest;
import com.aitutor.learning.dto.HomeworkCreateRequest;
import com.aitutor.learning.dto.HomeworkDetailVo;
import com.aitutor.learning.dto.HomeworkGradeRequest;
import com.aitutor.learning.dto.HomeworkListVo;
import com.aitutor.learning.dto.HomeworkQuestionOptionVo;
import com.aitutor.learning.dto.HomeworkQuestionRequest;
import com.aitutor.learning.dto.HomeworkQuestionVo;
import com.aitutor.learning.dto.HomeworkSubmissionAnswerVo;
import com.aitutor.learning.dto.HomeworkSubmissionDetailVo;
import com.aitutor.learning.dto.HomeworkSubmissionListVo;
import com.aitutor.learning.dto.HomeworkUpdateRequest;
import com.aitutor.learning.dto.QuestionAnswerVo;
import com.aitutor.learning.dto.QuestionKnowledgePointVo;
import com.aitutor.learning.dto.QuestionOptionVo;
import com.aitutor.learning.entity.Homework;
import com.aitutor.learning.entity.HomeworkQuestion;
import com.aitutor.learning.entity.HomeworkSubmission;
import com.aitutor.learning.entity.HomeworkSubmissionAnswer;
import com.aitutor.learning.entity.KnowledgePoint;
import com.aitutor.learning.entity.Question;
import com.aitutor.learning.entity.QuestionAnswer;
import com.aitutor.learning.entity.QuestionKnowledgePoint;
import com.aitutor.learning.entity.QuestionOption;
import com.aitutor.learning.entity.QuestionVersion;
import com.aitutor.learning.entity.Subject;
import com.aitutor.learning.mapper.HomeworkMapper;
import com.aitutor.learning.mapper.HomeworkQuestionMapper;
import com.aitutor.learning.mapper.HomeworkSubmissionAnswerMapper;
import com.aitutor.learning.mapper.HomeworkSubmissionMapper;
import com.aitutor.learning.mapper.KnowledgePointMapper;
import com.aitutor.learning.mapper.QuestionAnswerMapper;
import com.aitutor.learning.mapper.QuestionKnowledgePointMapper;
import com.aitutor.learning.mapper.QuestionMapper;
import com.aitutor.learning.mapper.QuestionOptionMapper;
import com.aitutor.learning.mapper.QuestionVersionMapper;
import com.aitutor.learning.mapper.SubjectMapper;
import com.aitutor.learning.mapper.WrongQuestionMapper;
import com.aitutor.learning.model.HomeworkStatus;
import com.aitutor.learning.model.QuestionStatus;
import com.aitutor.learning.model.SubmissionStatus;
import com.aitutor.student.entity.Student;
import com.aitutor.student.mapper.StudentMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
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
 * 教师端作业服务：草稿布置、发布/关闭状态流转、学生提交进度、人工批改与题目引用保护。
 * <p>核心规则：
 * <ul>
 *     <li>作业绑定题目已发布版本与分值，草稿可编辑，发布后内容与题目版本锁定；</li>
 *     <li>发布时为当前租户全部在读学生生成 {@code PENDING_SUBMIT} 提交记录；</li>
 *     <li>学生提交后进入 {@code PENDING_GRADE}，教师逐题人工评分后进入 {@code GRADED}，不可重复批改；</li>
 *     <li>仅草稿作业可删除；已发布/已关闭作业保留记录并继续受题目引用保护。</li>
 * </ul>
 */
@Service
public class HomeworkService {

    private static final long MAX_PAGE_SIZE = 100L;
    private static final int MAX_QUESTION_OPTIONS = 200;
    private static final int MAX_OPTION_QUERY_ROWS = 500;
    private static final int ACTIVE_STUDENT_STATUS = 1;
    private static final String ANSWER_CONTENT_EMPTY = "";

    private final HomeworkMapper homeworkMapper;
    private final HomeworkQuestionMapper homeworkQuestionMapper;
    private final HomeworkSubmissionMapper homeworkSubmissionMapper;
    private final HomeworkSubmissionAnswerMapper homeworkSubmissionAnswerMapper;
    private final SubjectMapper subjectMapper;
    private final QuestionMapper questionMapper;
    private final QuestionVersionMapper questionVersionMapper;
    private final QuestionOptionMapper questionOptionMapper;
    private final QuestionAnswerMapper questionAnswerMapper;
    private final QuestionKnowledgePointMapper questionKnowledgePointMapper;
    private final KnowledgePointMapper knowledgePointMapper;
    private final StudentMapper studentMapper;
    private final WrongQuestionMapper wrongQuestionMapper;

    public HomeworkService(HomeworkMapper homeworkMapper,
                           HomeworkQuestionMapper homeworkQuestionMapper,
                           HomeworkSubmissionMapper homeworkSubmissionMapper,
                           HomeworkSubmissionAnswerMapper homeworkSubmissionAnswerMapper,
                           SubjectMapper subjectMapper,
                           QuestionMapper questionMapper,
                           QuestionVersionMapper questionVersionMapper,
                           QuestionOptionMapper questionOptionMapper,
                           QuestionAnswerMapper questionAnswerMapper,
                           QuestionKnowledgePointMapper questionKnowledgePointMapper,
                           KnowledgePointMapper knowledgePointMapper,
                           StudentMapper studentMapper,
                           WrongQuestionMapper wrongQuestionMapper) {
        this.homeworkMapper = homeworkMapper;
        this.homeworkQuestionMapper = homeworkQuestionMapper;
        this.homeworkSubmissionMapper = homeworkSubmissionMapper;
        this.homeworkSubmissionAnswerMapper = homeworkSubmissionAnswerMapper;
        this.subjectMapper = subjectMapper;
        this.questionMapper = questionMapper;
        this.questionVersionMapper = questionVersionMapper;
        this.questionOptionMapper = questionOptionMapper;
        this.questionAnswerMapper = questionAnswerMapper;
        this.questionKnowledgePointMapper = questionKnowledgePointMapper;
        this.knowledgePointMapper = knowledgePointMapper;
        this.studentMapper = studentMapper;
        this.wrongQuestionMapper = wrongQuestionMapper;
    }

    /* ============================ 查询 ============================ */

    @Transactional(readOnly = true)
    public PageResponse<HomeworkListVo> page(long page, long size, String keyword, Long subjectId,
                                             String status) {
        long current = Math.max(page, 1);
        long pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String normalizedStatus = normalizeHomeworkStatusFilter(status);
        String trimmedKeyword = trimToNull(keyword);

        LambdaQueryWrapper<Homework> wrapper = Wrappers.<Homework>lambdaQuery()
                .eq(subjectId != null, Homework::getSubjectId, subjectId)
                .eq(normalizedStatus != null, Homework::getStatus, normalizedStatus);
        if (trimmedKeyword != null) {
            wrapper.and(w -> w.like(Homework::getHomeworkCode, trimmedKeyword)
                    .or().like(Homework::getTitle, trimmedKeyword));
        }
        wrapper.orderByDesc(Homework::getUpdatedAt).orderByDesc(Homework::getId);

        Page<Homework> result = homeworkMapper.selectPage(Page.of(current, pageSize), wrapper);
        return PageResponse.of(buildListVos(result.getRecords()), result.getTotal(), current, pageSize);
    }

    @Transactional(readOnly = true)
    public HomeworkDetailVo getById(Long id) {
        Homework homework = requireHomework(id);
        Subject subject = subjectMapper.selectById(homework.getSubjectId());
        List<HomeworkQuestion> links = loadHomeworkQuestions(homework.getId());
        List<HomeworkQuestionVo> questions = buildTeacherQuestionVos(links);
        SubmissionStats stats = loadSubmissionStats(List.of(homework.getId()))
                .getOrDefault(homework.getId(), SubmissionStats.empty());
        return new HomeworkDetailVo(
                homework.getId(),
                homework.getTenantId(),
                homework.getSubjectId(),
                subject == null ? null : subject.getSubjectName(),
                homework.getHomeworkCode(),
                homework.getTitle(),
                homework.getDescription(),
                homework.getStatus(),
                homework.getDueAt(),
                homework.getTotalScore(),
                links.size(),
                homework.getPublishedAt(),
                homework.getPublishedBy(),
                stats.total(),
                stats.pendingSubmit(),
                stats.pendingGrade(),
                stats.graded(),
                questions,
                homework.getCreatedAt(),
                homework.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public List<HomeworkQuestionOptionVo> listQuestionOptions(Long subjectId, String keyword) {
        if (subjectId != null) {
            requireSubject(subjectId);
        }
        String trimmedKeyword = trimToNull(keyword);

        LambdaQueryWrapper<Question> wrapper = Wrappers.<Question>lambdaQuery()
                .eq(Question::getStatus, QuestionStatus.PUBLISHED.name())
                .eq(subjectId != null, Question::getSubjectId, subjectId)
                .orderByDesc(Question::getUpdatedAt)
                .orderByDesc(Question::getId);
        Page<Question> page = questionMapper.selectPage(Page.of(1, MAX_OPTION_QUERY_ROWS), wrapper);
        List<Question> questions = page.getRecords();
        if (questions.isEmpty()) {
            return List.of();
        }
        Map<Long, QuestionVersion> publishedVersions = loadPublishedVersions(
                questions.stream().map(Question::getId).toList());
        List<HomeworkQuestionOptionVo> result = new ArrayList<>();
        for (Question question : questions) {
            QuestionVersion version = publishedVersions.get(question.getId());
            if (version == null) {
                continue;
            }
            if (trimmedKeyword != null
                    && !containsIgnoreCase(question.getQuestionCode(), trimmedKeyword)
                    && !containsIgnoreCase(version.getStem(), trimmedKeyword)) {
                continue;
            }
            result.add(new HomeworkQuestionOptionVo(
                    question.getId(),
                    question.getQuestionCode(),
                    question.getQuestionType(),
                    version.getStem(),
                    version.getDifficulty(),
                    version.getGradeMin(),
                    version.getGradeMax(),
                    version.getVersionNo()));
            if (result.size() >= MAX_QUESTION_OPTIONS) {
                break;
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public PageResponse<HomeworkSubmissionListVo> pageSubmissions(Long homeworkId, long page, long size,
                                                                  String status, String studentKeyword) {
        requireHomework(homeworkId);
        long current = Math.max(page, 1);
        long pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String normalizedStatus = normalizeSubmissionStatusFilter(status);
        String trimmedKeyword = trimToNull(studentKeyword);

        Set<Long> matchedStudentIds = null;
        if (trimmedKeyword != null) {
            matchedStudentIds = studentMapper.selectList(Wrappers.<Student>lambdaQuery()
                            .and(w -> w.like(Student::getName, trimmedKeyword)
                                    .or().like(Student::getStudentNo, trimmedKeyword)))
                    .stream()
                    .map(Student::getId)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            if (matchedStudentIds.isEmpty()) {
                return PageResponse.of(List.of(), 0, current, pageSize);
            }
        }

        LambdaQueryWrapper<HomeworkSubmission> wrapper = Wrappers.<HomeworkSubmission>lambdaQuery()
                .eq(HomeworkSubmission::getHomeworkId, homeworkId)
                .eq(normalizedStatus != null, HomeworkSubmission::getStatus, normalizedStatus)
                .in(matchedStudentIds != null, HomeworkSubmission::getStudentId, matchedStudentIds)
                .orderByAsc(HomeworkSubmission::getId);
        Page<HomeworkSubmission> result = homeworkSubmissionMapper.selectPage(
                Page.of(current, pageSize), wrapper);

        Map<Long, Student> students = loadStudents(result.getRecords().stream()
                .map(HomeworkSubmission::getStudentId)
                .collect(Collectors.toSet()));
        List<HomeworkSubmissionListVo> records = result.getRecords().stream()
                .map(submission -> {
                    Student student = students.get(submission.getStudentId());
                    return new HomeworkSubmissionListVo(
                            submission.getId(),
                            submission.getHomeworkId(),
                            submission.getStudentId(),
                            student == null ? null : student.getStudentNo(),
                            student == null ? null : student.getName(),
                            submission.getStatus(),
                            submission.getSubmittedAt(),
                            submission.getGradedAt(),
                            submission.getGradedBy(),
                            submission.getTotalScore(),
                            submission.getCreatedAt(),
                            submission.getUpdatedAt());
                })
                .toList();
        return PageResponse.of(records, result.getTotal(), current, pageSize);
    }

    @Transactional(readOnly = true)
    public HomeworkSubmissionDetailVo getSubmission(Long homeworkId, Long submissionId) {
        Homework homework = requireHomework(homeworkId);
        HomeworkSubmission submission = requireSubmission(homeworkId, submissionId);
        return buildSubmissionDetail(homework, submission);
    }

    /* ============================ 草稿 CRUD ============================ */

    @Transactional
    public HomeworkDetailVo create(HomeworkCreateRequest request) {
        Subject subject = requireSubject(request.subjectId());
        String homeworkCode = request.homeworkCode().trim();
        ensureHomeworkCodeUnique(homeworkCode, null);
        ValidatedQuestions validated = validateQuestions(subject.getId(), request.questions());

        Homework homework = new Homework();
        homework.setSubjectId(subject.getId());
        homework.setHomeworkCode(homeworkCode);
        homework.setTitle(request.title().trim());
        homework.setDescription(trimToNull(request.description()));
        homework.setStatus(HomeworkStatus.DRAFT.name());
        homework.setDueAt(request.dueAt());
        homework.setTotalScore(validated.totalScore());
        homeworkMapper.insert(homework);

        for (ValidatedQuestion item : validated.questions()) {
            insertHomeworkQuestion(homework.getId(), subject.getId(), item);
        }
        return getById(homework.getId());
    }

    @Transactional
    public HomeworkDetailVo update(Long id, HomeworkUpdateRequest request) {
        Homework homework = requireHomework(id);
        if (!HomeworkStatus.DRAFT.name().equals(homework.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "只有草稿作业可以编辑");
        }
        Subject subject = requireSubject(homework.getSubjectId());
        ValidatedQuestions validated = validateQuestions(subject.getId(), request.questions());

        homework.setTitle(request.title().trim());
        homework.setDescription(trimToNull(request.description()));
        homework.setDueAt(request.dueAt());
        homework.setTotalScore(validated.totalScore());
        homeworkMapper.updateById(homework);

        syncHomeworkQuestions(homework.getId(), subject.getId(), validated.questions());
        return getById(homework.getId());
    }

    @Transactional
    public void delete(Long id) {
        Homework homework = requireHomework(id);
        if (!HomeworkStatus.DRAFT.name().equals(homework.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "只有草稿作业可以删除，已发布作业请关闭");
        }
        homeworkQuestionMapper.delete(Wrappers.<HomeworkQuestion>lambdaQuery()
                .eq(HomeworkQuestion::getHomeworkId, homework.getId()));
        int affected = homeworkMapper.deleteById(homework.getId());
        if (affected == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "作业不存在或已被删除");
        }
    }

    /* ============================ 发布 / 关闭 ============================ */

    @Transactional
    public HomeworkDetailVo publish(Long id) {
        Homework homework = requireHomeworkForUpdate(id);
        if (HomeworkStatus.PUBLISHED.name().equals(homework.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "作业已发布，不可重复发布");
        }
        if (HomeworkStatus.CLOSED.name().equals(homework.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "已关闭的作业不可发布");
        }

        List<HomeworkQuestion> links = loadHomeworkQuestions(homework.getId());
        if (links.isEmpty()) {
            throw new BusinessException(ResultCode.CONFLICT, "作业至少需要一道题目，无法发布");
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (homework.getDueAt() != null && !homework.getDueAt().isAfter(now)) {
            throw new BusinessException(ResultCode.CONFLICT, "作业截止时间已过，无法发布");
        }

        // 发布时重新校验题目状态，并将绑定版本刷新为当前最新已发布版本，随后锁定
        for (HomeworkQuestion link : links) {
            Question question = questionMapper.selectById(link.getQuestionId());
            String label = question == null
                    ? String.valueOf(link.getQuestionId()) : question.getQuestionCode();
            if (question == null || !QuestionStatus.PUBLISHED.name().equals(question.getStatus())) {
                throw new BusinessException(ResultCode.CONFLICT,
                        "题目「" + label + "」不存在或已下架，无法发布作业");
            }
            QuestionVersion currentPublished = findPublishedVersion(question.getId());
            if (currentPublished == null) {
                throw new BusinessException(ResultCode.CONFLICT,
                        "题目「" + label + "」尚未发布，无法发布作业");
            }
            if (!currentPublished.getId().equals(link.getQuestionVersionId())) {
                link.setQuestionVersionId(currentPublished.getId());
                homeworkQuestionMapper.updateById(link);
            }
        }

        homework.setStatus(HomeworkStatus.PUBLISHED.name());
        homework.setPublishedAt(now);
        homework.setPublishedBy(TenantContext.getUserId());
        homeworkMapper.updateById(homework);

        // 为当前租户全部在读学生生成待提交记录
        List<Student> activeStudents = studentMapper.selectList(Wrappers.<Student>lambdaQuery()
                .eq(Student::getStatus, ACTIVE_STUDENT_STATUS)
                .orderByAsc(Student::getId));
        for (Student student : activeStudents) {
            HomeworkSubmission submission = new HomeworkSubmission();
            submission.setHomeworkId(homework.getId());
            submission.setStudentId(student.getId());
            submission.setStatus(SubmissionStatus.PENDING_SUBMIT.name());
            homeworkSubmissionMapper.insert(submission);
        }
        return getById(homework.getId());
    }

    @Transactional
    public HomeworkDetailVo close(Long id) {
        Homework homework = requireHomeworkForUpdate(id);
        if (HomeworkStatus.CLOSED.name().equals(homework.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "作业已关闭，不可重复关闭");
        }
        if (!HomeworkStatus.PUBLISHED.name().equals(homework.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "只有已发布作业可以关闭");
        }
        homework.setStatus(HomeworkStatus.CLOSED.name());
        homeworkMapper.updateById(homework);
        return getById(homework.getId());
    }

    /* ============================ 人工批改 ============================ */

    @Transactional
    public HomeworkSubmissionDetailVo grade(Long homeworkId, Long submissionId, HomeworkGradeRequest request) {
        Homework homework = requireHomework(homeworkId);
        HomeworkSubmission submission = requireSubmissionForUpdate(homeworkId, submissionId);
        if (SubmissionStatus.PENDING_SUBMIT.name().equals(submission.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "学生尚未提交作业，无法批改");
        }
        if (SubmissionStatus.GRADED.name().equals(submission.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "作业已批改，不可重复批改");
        }

        List<HomeworkQuestion> links = loadHomeworkQuestions(homework.getId());
        Map<Long, HomeworkQuestion> linkByQuestion = links.stream()
                .collect(Collectors.toMap(HomeworkQuestion::getQuestionId, Function.identity(),
                        (first, second) -> first, LinkedHashMap::new));
        Map<Long, HomeworkAnswerGradeRequest> gradeByQuestion = new LinkedHashMap<>();
        for (HomeworkAnswerGradeRequest item : request.answers()) {
            if (item == null || item.questionId() == null) {
                throw badRequest("answers: 题目 ID 不能为空");
            }
            HomeworkQuestion link = linkByQuestion.get(item.questionId());
            if (link == null) {
                throw badRequest("answers: 题目不属于当前作业");
            }
            if (gradeByQuestion.containsKey(item.questionId())) {
                throw badRequest("answers: 同一题目不能重复评分");
            }
            if (item.score() == null || item.score() < 0 || item.score() > link.getScore()) {
                throw badRequest("answers: 题目 " + item.questionId()
                        + " 得分必须在 0-" + link.getScore() + " 之间");
            }
            gradeByQuestion.put(item.questionId(), item);
        }
        if (gradeByQuestion.size() != links.size()) {
            throw badRequest("answers: 必须为作业全部题目评分");
        }

        Map<Long, HomeworkSubmissionAnswer> existingAnswers = homeworkSubmissionAnswerMapper.selectList(
                        Wrappers.<HomeworkSubmissionAnswer>lambdaQuery()
                                .eq(HomeworkSubmissionAnswer::getSubmissionId, submission.getId()))
                .stream()
                .collect(Collectors.toMap(HomeworkSubmissionAnswer::getQuestionId, Function.identity(),
                        (first, second) -> first, LinkedHashMap::new));

        int totalScore = 0;
        for (HomeworkQuestion link : links) {
            HomeworkAnswerGradeRequest grade = gradeByQuestion.get(link.getQuestionId());
            HomeworkSubmissionAnswer answer = existingAnswers.get(link.getQuestionId());
            if (answer == null) {
                answer = new HomeworkSubmissionAnswer();
                answer.setHomeworkId(homework.getId());
                answer.setSubmissionId(submission.getId());
                answer.setQuestionId(link.getQuestionId());
                answer.setQuestionVersionId(link.getQuestionVersionId());
                answer.setAnswerContent(ANSWER_CONTENT_EMPTY);
                answer.setScore(grade.score());
                answer.setComment(trimToNull(grade.comment()));
                homeworkSubmissionAnswerMapper.insert(answer);
            } else {
                answer.setScore(grade.score());
                answer.setComment(trimToNull(grade.comment()));
                homeworkSubmissionAnswerMapper.updateById(answer);
            }
            totalScore += grade.score();
        }

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        submission.setStatus(SubmissionStatus.GRADED.name());
        submission.setTotalScore(totalScore);
        submission.setGradedAt(now);
        submission.setGradedBy(TenantContext.getUserId());
        submission.setTeacherComment(trimToNull(request.teacherComment()));
        homeworkSubmissionMapper.updateById(submission);

        long expectedWrongCount = links.stream()
                .filter(link -> gradeByQuestion.get(link.getQuestionId()).score() < link.getScore())
                .count();
        int archivedCount = wrongQuestionMapper.archive(TenantContext.getRequiredTenantId(), submission.getId());
        if (archivedCount != expectedWrongCount) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "失分题归档数量与批改结果不一致");
        }

        return buildSubmissionDetail(homework, submission);
    }

    /* ============================ 题目关联同步 ============================ */

    private ValidatedQuestions validateQuestions(Long subjectId, List<HomeworkQuestionRequest> items) {
        if (items == null || items.isEmpty()) {
            throw badRequest("questions: 作业题目不能为空");
        }
        Set<Long> seen = new HashSet<>();
        List<ValidatedQuestion> questions = new ArrayList<>();
        int totalScore = 0;
        int sortOrder = 0;
        for (HomeworkQuestionRequest item : items) {
            if (item == null || item.questionId() == null) {
                throw badRequest("questions: 题目 ID 不能为空");
            }
            if (item.score() == null || item.score() < 1 || item.score() > 100) {
                throw badRequest("questions: 题目分值只能为 1-100");
            }
            if (!seen.add(item.questionId())) {
                throw badRequest("questions: 同一题目不能重复");
            }
            Question question = questionMapper.selectById(item.questionId());
            if (question == null) {
                throw new BusinessException(ResultCode.NOT_FOUND, "题目不存在");
            }
            if (!subjectId.equals(question.getSubjectId())) {
                throw badRequest("questions: 题目不属于当前作业科目");
            }
            if (!QuestionStatus.PUBLISHED.name().equals(question.getStatus())) {
                throw badRequest("questions: 只能选择已发布题目");
            }
            QuestionVersion published = findPublishedVersion(question.getId());
            if (published == null) {
                throw badRequest("questions: 题目尚未发布");
            }
            questions.add(new ValidatedQuestion(question.getId(), published.getId(),
                    item.score(), sortOrder++));
            totalScore += item.score();
        }
        return new ValidatedQuestions(questions, totalScore);
    }

    private void syncHomeworkQuestions(Long homeworkId, Long subjectId, List<ValidatedQuestion> items) {
        List<HomeworkQuestion> existing = homeworkQuestionMapper.selectList(
                Wrappers.<HomeworkQuestion>lambdaQuery()
                        .eq(HomeworkQuestion::getHomeworkId, homeworkId)
                        .orderByAsc(HomeworkQuestion::getSortOrder)
                        .orderByAsc(HomeworkQuestion::getId));
        Map<Long, HomeworkQuestion> existingByQuestion = existing.stream()
                .collect(Collectors.toMap(HomeworkQuestion::getQuestionId, Function.identity(),
                        (first, second) -> first, LinkedHashMap::new));
        Set<Long> targetQuestionIds = items.stream()
                .map(ValidatedQuestion::questionId)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        for (ValidatedQuestion item : items) {
            HomeworkQuestion link = existingByQuestion.get(item.questionId());
            if (link != null) {
                link.setQuestionVersionId(item.questionVersionId());
                link.setScore(item.score());
                link.setSortOrder(item.sortOrder());
                homeworkQuestionMapper.updateById(link);
            } else {
                insertOrRestoreHomeworkQuestion(homeworkId, subjectId, item);
            }
        }
        for (HomeworkQuestion link : existing) {
            if (!targetQuestionIds.contains(link.getQuestionId())) {
                homeworkQuestionMapper.deleteById(link.getId());
            }
        }
    }

    private void insertHomeworkQuestion(Long homeworkId, Long subjectId, ValidatedQuestion item) {
        HomeworkQuestion link = new HomeworkQuestion();
        link.setSubjectId(subjectId);
        link.setHomeworkId(homeworkId);
        link.setQuestionId(item.questionId());
        link.setQuestionVersionId(item.questionVersionId());
        link.setScore(item.score());
        link.setSortOrder(item.sortOrder());
        homeworkQuestionMapper.insert(link);
    }

    private void insertOrRestoreHomeworkQuestion(Long homeworkId, Long subjectId, ValidatedQuestion item) {
        Long tenantId = TenantContext.getRequiredTenantId();
        int restored = homeworkQuestionMapper.restoreDeleted(
                tenantId,
                homeworkId,
                item.questionId(),
                item.questionVersionId(),
                item.score(),
                item.sortOrder(),
                TenantContext.getUserId(),
                OffsetDateTime.now(ZoneOffset.UTC));
        if (restored == 0) {
            insertHomeworkQuestion(homeworkId, subjectId, item);
        }
    }

    /* ============================ 视图组装 ============================ */

    private List<HomeworkListVo> buildListVos(List<Homework> homeworks) {
        if (homeworks.isEmpty()) {
            return List.of();
        }
        List<Long> homeworkIds = homeworks.stream().map(Homework::getId).toList();
        Map<Long, Subject> subjects = loadSubjects(homeworks.stream()
                .map(Homework::getSubjectId)
                .collect(Collectors.toSet()));
        Map<Long, Integer> questionCounts = new HashMap<>();
        homeworkQuestionMapper.selectList(Wrappers.<HomeworkQuestion>lambdaQuery()
                        .in(HomeworkQuestion::getHomeworkId, homeworkIds)
                        .select(HomeworkQuestion::getHomeworkId))
                .forEach(link -> questionCounts.merge(link.getHomeworkId(), 1, Integer::sum));
        Map<Long, SubmissionStats> stats = loadSubmissionStats(homeworkIds);

        List<HomeworkListVo> result = new ArrayList<>();
        for (Homework homework : homeworks) {
            Subject subject = subjects.get(homework.getSubjectId());
            SubmissionStats stat = stats.getOrDefault(homework.getId(), SubmissionStats.empty());
            result.add(new HomeworkListVo(
                    homework.getId(),
                    homework.getTenantId(),
                    homework.getSubjectId(),
                    subject == null ? null : subject.getSubjectName(),
                    homework.getHomeworkCode(),
                    homework.getTitle(),
                    homework.getStatus(),
                    homework.getDueAt(),
                    homework.getTotalScore(),
                    questionCounts.getOrDefault(homework.getId(), 0),
                    stat.total(),
                    stat.pendingGrade() + stat.graded(),
                    stat.graded(),
                    homework.getPublishedAt(),
                    homework.getCreatedAt(),
                    homework.getUpdatedAt()));
        }
        return result;
    }

    private Map<Long, SubmissionStats> loadSubmissionStats(List<Long> homeworkIds) {
        if (homeworkIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, SubmissionStats> stats = new HashMap<>();
        homeworkSubmissionMapper.selectList(Wrappers.<HomeworkSubmission>lambdaQuery()
                        .in(HomeworkSubmission::getHomeworkId, homeworkIds)
                        .select(HomeworkSubmission::getHomeworkId, HomeworkSubmission::getStatus))
                .forEach(submission -> stats.computeIfAbsent(submission.getHomeworkId(),
                        key -> new SubmissionStats()).add(submission.getStatus()));
        return stats;
    }

    private List<HomeworkQuestion> loadHomeworkQuestions(Long homeworkId) {
        return homeworkQuestionMapper.selectList(Wrappers.<HomeworkQuestion>lambdaQuery()
                .eq(HomeworkQuestion::getHomeworkId, homeworkId)
                .orderByAsc(HomeworkQuestion::getSortOrder)
                .orderByAsc(HomeworkQuestion::getId));
    }

    private List<HomeworkQuestionVo> buildTeacherQuestionVos(List<HomeworkQuestion> links) {
        if (links.isEmpty()) {
            return List.of();
        }
        Set<Long> questionIds = links.stream().map(HomeworkQuestion::getQuestionId)
                .collect(Collectors.toSet());
        Map<Long, Question> questions = questionMapper.selectBatchIds(questionIds).stream()
                .collect(Collectors.toMap(Question::getId, Function.identity()));
        List<Long> versionIds = links.stream().map(HomeworkQuestion::getQuestionVersionId).toList();
        Map<Long, QuestionVersion> versions = loadVersions(versionIds);
        Map<Long, List<QuestionOptionVo>> options = loadOptions(versionIds);
        Map<Long, List<QuestionKnowledgePointVo>> points = loadKnowledgePoints(versionIds);
        Map<Long, QuestionAnswerVo> answers = loadAnswers(versionIds);

        List<HomeworkQuestionVo> result = new ArrayList<>();
        for (HomeworkQuestion link : links) {
            Question question = questions.get(link.getQuestionId());
            QuestionVersion version = versions.get(link.getQuestionVersionId());
            result.add(new HomeworkQuestionVo(
                    link.getQuestionId(),
                    link.getQuestionVersionId(),
                    question == null ? null : question.getQuestionCode(),
                    question == null ? null : question.getQuestionType(),
                    version == null ? null : version.getStem(),
                    version == null ? null : version.getDifficulty(),
                    version == null ? null : version.getGradeMin(),
                    version == null ? null : version.getGradeMax(),
                    points.getOrDefault(link.getQuestionVersionId(), List.of()),
                    options.getOrDefault(link.getQuestionVersionId(), List.of()),
                    answers.get(link.getQuestionVersionId()),
                    link.getScore(),
                    link.getSortOrder()));
        }
        return result;
    }

    private HomeworkSubmissionDetailVo buildSubmissionDetail(Homework homework, HomeworkSubmission submission) {
        Student student = studentMapper.selectById(submission.getStudentId());
        Subject subject = subjectMapper.selectById(homework.getSubjectId());
        List<HomeworkQuestion> links = loadHomeworkQuestions(homework.getId());
        Map<Long, HomeworkSubmissionAnswer> answerByQuestion = homeworkSubmissionAnswerMapper.selectList(
                        Wrappers.<HomeworkSubmissionAnswer>lambdaQuery()
                                .eq(HomeworkSubmissionAnswer::getSubmissionId, submission.getId()))
                .stream()
                .collect(Collectors.toMap(HomeworkSubmissionAnswer::getQuestionId, Function.identity(),
                        (first, second) -> first, LinkedHashMap::new));

        List<HomeworkSubmissionAnswerVo> answers = buildSubmissionAnswerVos(links, answerByQuestion);
        return new HomeworkSubmissionDetailVo(
                submission.getId(),
                homework.getId(),
                homework.getHomeworkCode(),
                homework.getTitle(),
                homework.getSubjectId(),
                subject == null ? null : subject.getSubjectName(),
                submission.getStatus(),
                submission.getSubmittedAt(),
                submission.getGradedAt(),
                submission.getGradedBy(),
                submission.getTotalScore(),
                homework.getTotalScore(),
                submission.getTeacherComment(),
                submission.getStudentId(),
                student == null ? null : student.getStudentNo(),
                student == null ? null : student.getName(),
                answers,
                submission.getCreatedAt(),
                submission.getUpdatedAt());
    }

    private List<HomeworkSubmissionAnswerVo> buildSubmissionAnswerVos(
            List<HomeworkQuestion> links, Map<Long, HomeworkSubmissionAnswer> answerByQuestion) {
        if (links.isEmpty()) {
            return List.of();
        }
        Set<Long> questionIds = links.stream().map(HomeworkQuestion::getQuestionId)
                .collect(Collectors.toSet());
        Map<Long, Question> questions = questionMapper.selectBatchIds(questionIds).stream()
                .collect(Collectors.toMap(Question::getId, Function.identity()));
        List<Long> versionIds = links.stream().map(HomeworkQuestion::getQuestionVersionId).toList();
        Map<Long, QuestionVersion> versions = loadVersions(versionIds);
        Map<Long, List<QuestionOptionVo>> options = loadOptions(versionIds);
        Map<Long, List<QuestionKnowledgePointVo>> points = loadKnowledgePoints(versionIds);
        Map<Long, QuestionAnswerVo> answers = loadAnswers(versionIds);

        List<HomeworkSubmissionAnswerVo> result = new ArrayList<>();
        for (HomeworkQuestion link : links) {
            Question question = questions.get(link.getQuestionId());
            QuestionVersion version = versions.get(link.getQuestionVersionId());
            HomeworkSubmissionAnswer answer = answerByQuestion.get(link.getQuestionId());
            result.add(new HomeworkSubmissionAnswerVo(
                    answer == null ? null : answer.getId(),
                    link.getQuestionId(),
                    link.getQuestionVersionId(),
                    question == null ? null : question.getQuestionCode(),
                    question == null ? null : question.getQuestionType(),
                    version == null ? null : version.getStem(),
                    version == null ? null : version.getDifficulty(),
                    version == null ? null : version.getGradeMin(),
                    version == null ? null : version.getGradeMax(),
                    points.getOrDefault(link.getQuestionVersionId(), List.of()),
                    options.getOrDefault(link.getQuestionVersionId(), List.of()),
                    answers.get(link.getQuestionVersionId()),
                    link.getScore(),
                    link.getSortOrder(),
                    answer == null ? null : answer.getAnswerContent(),
                    answer == null ? null : answer.getScore(),
                    answer == null ? null : answer.getComment()));
        }
        return result;
    }

    /* ============================ 题目内容批量加载 ============================ */

    private Map<Long, QuestionVersion> loadVersions(Collection<Long> versionIds) {
        if (versionIds.isEmpty()) {
            return Map.of();
        }
        return questionVersionMapper.selectBatchIds(versionIds).stream()
                .collect(Collectors.toMap(QuestionVersion::getId, Function.identity()));
    }

    private Map<Long, List<QuestionOptionVo>> loadOptions(Collection<Long> versionIds) {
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

    private Map<Long, List<QuestionKnowledgePointVo>> loadKnowledgePoints(Collection<Long> versionIds) {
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

    private Map<Long, QuestionAnswerVo> loadAnswers(Collection<Long> versionIds) {
        if (versionIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, QuestionAnswerVo> result = new HashMap<>();
        for (QuestionAnswer answer : questionAnswerMapper.selectList(
                Wrappers.<QuestionAnswer>lambdaQuery()
                        .in(QuestionAnswer::getQuestionVersionId, versionIds))) {
            result.put(answer.getQuestionVersionId(), QuestionAnswerVo.from(answer));
        }
        return result;
    }

    /* ============================ 基础校验与辅助 ============================ */

    private Subject requireSubject(Long subjectId) {
        if (subjectId == null) {
            throw badRequest("subjectId: 所属科目不能为空");
        }
        Subject subject = subjectMapper.selectById(subjectId);
        if (subject == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "科目不存在");
        }
        return subject;
    }

    private Homework requireHomework(Long id) {
        Homework homework = homeworkMapper.selectById(id);
        if (homework == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "作业不存在");
        }
        return homework;
    }

    /**
     * 状态流转前锁定作业记录，避免并发重复发布/关闭或重复生成学生提交记录。
     */
    private Homework requireHomeworkForUpdate(Long id) {
        Homework homework = homeworkMapper.selectOne(Wrappers.<Homework>lambdaQuery()
                .eq(Homework::getId, id)
                .last("FOR UPDATE"));
        if (homework == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "作业不存在");
        }
        return homework;
    }

    private HomeworkSubmission requireSubmission(Long homeworkId, Long submissionId) {
        HomeworkSubmission submission = homeworkSubmissionMapper.selectById(submissionId);
        if (submission == null || !homeworkId.equals(submission.getHomeworkId())) {
            throw new BusinessException(ResultCode.NOT_FOUND, "作业提交不存在");
        }
        return submission;
    }

    /**
     * 批改前锁定提交记录，避免并发重复批改互相覆盖。
     */
    private HomeworkSubmission requireSubmissionForUpdate(Long homeworkId, Long submissionId) {
        HomeworkSubmission submission = homeworkSubmissionMapper.selectOne(
                Wrappers.<HomeworkSubmission>lambdaQuery()
                        .eq(HomeworkSubmission::getId, submissionId)
                        .eq(HomeworkSubmission::getHomeworkId, homeworkId)
                        .last("FOR UPDATE"));
        if (submission == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "作业提交不存在");
        }
        return submission;
    }

    private QuestionVersion findPublishedVersion(Long questionId) {
        return questionVersionMapper.selectOne(Wrappers.<QuestionVersion>lambdaQuery()
                .eq(QuestionVersion::getQuestionId, questionId)
                .eq(QuestionVersion::getStatus, QuestionStatus.PUBLISHED.name())
                .orderByDesc(QuestionVersion::getVersionNo)
                .last("LIMIT 1"));
    }

    private Map<Long, QuestionVersion> loadPublishedVersions(Collection<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return Map.of();
        }
        return questionVersionMapper.selectList(Wrappers.<QuestionVersion>lambdaQuery()
                        .eq(QuestionVersion::getStatus, QuestionStatus.PUBLISHED.name())
                        .in(QuestionVersion::getQuestionId, questionIds))
                .stream()
                .collect(Collectors.toMap(QuestionVersion::getQuestionId, Function.identity(),
                        (first, second) -> first.getVersionNo() >= second.getVersionNo() ? first : second));
    }

    private Map<Long, Subject> loadSubjects(Set<Long> subjectIds) {
        if (subjectIds.isEmpty()) {
            return Map.of();
        }
        return subjectMapper.selectBatchIds(subjectIds).stream()
                .collect(Collectors.toMap(Subject::getId, Function.identity()));
    }

    private Map<Long, Student> loadStudents(Set<Long> studentIds) {
        if (studentIds.isEmpty()) {
            return Map.of();
        }
        return studentMapper.selectBatchIds(studentIds).stream()
                .collect(Collectors.toMap(Student::getId, Function.identity()));
    }

    private void ensureHomeworkCodeUnique(String homeworkCode, Long excludeId) {
        LambdaQueryWrapper<Homework> wrapper = Wrappers.<Homework>lambdaQuery()
                .eq(Homework::getHomeworkCode, homeworkCode)
                .ne(excludeId != null, Homework::getId, excludeId);
        if (homeworkMapper.selectCount(wrapper) > 0) {
            throw new BusinessException(ResultCode.CONFLICT, "作业编码已存在：" + homeworkCode);
        }
    }

    private String normalizeHomeworkStatusFilter(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String normalized = status.trim();
        if (!HomeworkStatus.isValid(normalized)) {
            throw badRequest("状态取值只能为 DRAFT/PUBLISHED/CLOSED");
        }
        return normalized;
    }

    private String normalizeSubmissionStatusFilter(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String normalized = status.trim();
        if (!SubmissionStatus.isValid(normalized)) {
            throw badRequest("状态取值只能为 PENDING_SUBMIT/PENDING_GRADE/GRADED");
        }
        return normalized;
    }

    private boolean containsIgnoreCase(String value, String keyword) {
        return value != null && value.toLowerCase().contains(keyword.toLowerCase());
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

    private record ValidatedQuestion(Long questionId, Long questionVersionId, Integer score, Integer sortOrder) {
    }

    private record ValidatedQuestions(List<ValidatedQuestion> questions, Integer totalScore) {
    }

    private static final class SubmissionStats {
        private int pendingSubmit;
        private int pendingGrade;
        private int graded;

        void add(String status) {
            if (SubmissionStatus.PENDING_SUBMIT.name().equals(status)) {
                pendingSubmit++;
            } else if (SubmissionStatus.PENDING_GRADE.name().equals(status)) {
                pendingGrade++;
            } else if (SubmissionStatus.GRADED.name().equals(status)) {
                graded++;
            }
        }

        int total() {
            return pendingSubmit + pendingGrade + graded;
        }

        int pendingSubmit() {
            return pendingSubmit;
        }

        int pendingGrade() {
            return pendingGrade;
        }

        int graded() {
            return graded;
        }

        static SubmissionStats empty() {
            return new SubmissionStats();
        }
    }
}
