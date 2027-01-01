package com.aitutor.learning.service;

import com.aitutor.common.api.PageResponse;
import com.aitutor.common.api.ResultCode;
import com.aitutor.common.exception.BusinessException;
import com.aitutor.common.tenant.TenantContext;
import com.aitutor.learning.dto.HomeworkAnswerSubmitRequest;
import com.aitutor.learning.dto.HomeworkSubmitRequest;
import com.aitutor.learning.dto.QuestionKnowledgePointVo;
import com.aitutor.learning.dto.QuestionOptionVo;
import com.aitutor.learning.dto.StudentHomeworkDetailVo;
import com.aitutor.learning.dto.StudentHomeworkListVo;
import com.aitutor.learning.dto.StudentHomeworkQuestionVo;
import com.aitutor.learning.dto.StudentSubmissionAnswerVo;
import com.aitutor.learning.dto.StudentSubmissionVo;
import com.aitutor.learning.entity.Homework;
import com.aitutor.learning.entity.HomeworkQuestion;
import com.aitutor.learning.entity.HomeworkSubmission;
import com.aitutor.learning.entity.HomeworkSubmissionAnswer;
import com.aitutor.learning.entity.KnowledgePoint;
import com.aitutor.learning.entity.Question;
import com.aitutor.learning.entity.QuestionKnowledgePoint;
import com.aitutor.learning.entity.QuestionOption;
import com.aitutor.learning.entity.QuestionVersion;
import com.aitutor.learning.entity.Subject;
import com.aitutor.learning.mapper.HomeworkMapper;
import com.aitutor.learning.mapper.HomeworkQuestionMapper;
import com.aitutor.learning.mapper.HomeworkSubmissionAnswerMapper;
import com.aitutor.learning.mapper.HomeworkSubmissionMapper;
import com.aitutor.learning.mapper.KnowledgePointMapper;
import com.aitutor.learning.mapper.QuestionKnowledgePointMapper;
import com.aitutor.learning.mapper.QuestionMapper;
import com.aitutor.learning.mapper.QuestionOptionMapper;
import com.aitutor.learning.mapper.QuestionVersionMapper;
import com.aitutor.learning.mapper.SubjectMapper;
import com.aitutor.learning.model.HomeworkStatus;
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
 * 学生端作业服务：查看本人作业、提交作答、查看批改结果。
 * <p>安全边界：
 * <ul>
 *     <li>不注入 {@code QuestionAnswerMapper}，从数据访问层保证不读取题库参考答案与解析；</li>
 *     <li>通过当前登录用户解析 {@code student.user_id} 对应的本人档案，绝不接受客户端传入学生 ID；</li>
 *     <li>仅返回本人已分配作业；作业发布后才生成提交记录，草稿作业与跨租户作业统一 404；</li>
 *     <li>响应 DTO 不包含 answerData、referenceAnswer、explanation、scoringRubric 或正确性标记；</li>
 *     <li>未批改前不返回教师评分与批注，答案内容仅返回学生本人作答。</li>
 * </ul>
 */
@Service
public class StudentHomeworkService {

    private static final long MAX_PAGE_SIZE = 100L;
    private static final String ANSWER_CONTENT_EMPTY = "";

    private final HomeworkMapper homeworkMapper;
    private final HomeworkQuestionMapper homeworkQuestionMapper;
    private final HomeworkSubmissionMapper homeworkSubmissionMapper;
    private final HomeworkSubmissionAnswerMapper homeworkSubmissionAnswerMapper;
    private final QuestionMapper questionMapper;
    private final QuestionVersionMapper questionVersionMapper;
    private final QuestionOptionMapper questionOptionMapper;
    private final QuestionKnowledgePointMapper questionKnowledgePointMapper;
    private final KnowledgePointMapper knowledgePointMapper;
    private final SubjectMapper subjectMapper;
    private final StudentMapper studentMapper;

    public StudentHomeworkService(HomeworkMapper homeworkMapper,
                                  HomeworkQuestionMapper homeworkQuestionMapper,
                                  HomeworkSubmissionMapper homeworkSubmissionMapper,
                                  HomeworkSubmissionAnswerMapper homeworkSubmissionAnswerMapper,
                                  QuestionMapper questionMapper,
                                  QuestionVersionMapper questionVersionMapper,
                                  QuestionOptionMapper questionOptionMapper,
                                  QuestionKnowledgePointMapper questionKnowledgePointMapper,
                                  KnowledgePointMapper knowledgePointMapper,
                                  SubjectMapper subjectMapper,
                                  StudentMapper studentMapper) {
        this.homeworkMapper = homeworkMapper;
        this.homeworkQuestionMapper = homeworkQuestionMapper;
        this.homeworkSubmissionMapper = homeworkSubmissionMapper;
        this.homeworkSubmissionAnswerMapper = homeworkSubmissionAnswerMapper;
        this.questionMapper = questionMapper;
        this.questionVersionMapper = questionVersionMapper;
        this.questionOptionMapper = questionOptionMapper;
        this.questionKnowledgePointMapper = questionKnowledgePointMapper;
        this.knowledgePointMapper = knowledgePointMapper;
        this.subjectMapper = subjectMapper;
        this.studentMapper = studentMapper;
    }

    /* ============================ 查询 ============================ */

    @Transactional(readOnly = true)
    public PageResponse<StudentHomeworkListVo> page(long page, long size, String status) {
        Student student = resolveCurrentStudent();
        long current = Math.max(page, 1);
        long pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String normalizedStatus = normalizeSubmissionStatusFilter(status);

        LambdaQueryWrapper<HomeworkSubmission> wrapper = Wrappers.<HomeworkSubmission>lambdaQuery()
                .eq(HomeworkSubmission::getStudentId, student.getId())
                .eq(normalizedStatus != null, HomeworkSubmission::getStatus, normalizedStatus)
                .orderByDesc(HomeworkSubmission::getId);
        Page<HomeworkSubmission> result = homeworkSubmissionMapper.selectPage(
                Page.of(current, pageSize), wrapper);
        List<HomeworkSubmission> submissions = result.getRecords();
        if (submissions.isEmpty()) {
            return PageResponse.of(List.of(), result.getTotal(), current, pageSize);
        }

        List<Long> homeworkIds = submissions.stream()
                .map(HomeworkSubmission::getHomeworkId)
                .distinct()
                .toList();
        Map<Long, Homework> homeworks = homeworkMapper.selectBatchIds(homeworkIds).stream()
                .collect(Collectors.toMap(Homework::getId, Function.identity()));
        Map<Long, Subject> subjects = loadSubjects(homeworks.values().stream()
                .map(Homework::getSubjectId)
                .collect(Collectors.toSet()));
        Map<Long, Integer> questionCounts = new HashMap<>();
        homeworkQuestionMapper.selectList(Wrappers.<HomeworkQuestion>lambdaQuery()
                        .in(HomeworkQuestion::getHomeworkId, homeworkIds)
                        .select(HomeworkQuestion::getHomeworkId))
                .forEach(link -> questionCounts.merge(link.getHomeworkId(), 1, Integer::sum));

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        List<StudentHomeworkListVo> records = new ArrayList<>();
        for (HomeworkSubmission submission : submissions) {
            Homework homework = homeworks.get(submission.getHomeworkId());
            if (homework == null) {
                continue;
            }
            Subject subject = subjects.get(homework.getSubjectId());
            boolean graded = SubmissionStatus.GRADED.name().equals(submission.getStatus());
            records.add(new StudentHomeworkListVo(
                    homework.getId(),
                    homework.getHomeworkCode(),
                    homework.getTitle(),
                    homework.getSubjectId(),
                    subject == null ? null : subject.getSubjectName(),
                    homework.getStatus(),
                    homework.getDueAt(),
                    homework.getTotalScore(),
                    questionCounts.getOrDefault(homework.getId(), 0),
                    homework.getPublishedAt(),
                    submission.getId(),
                    submission.getStatus(),
                    submission.getSubmittedAt(),
                    submission.getGradedAt(),
                    graded ? submission.getTotalScore() : null,
                    graded ? submission.getTeacherComment() : null,
                    canSubmit(homework, submission, now)));
        }
        return PageResponse.of(records, result.getTotal(), current, pageSize);
    }

    @Transactional(readOnly = true)
    public StudentHomeworkDetailVo getById(Long homeworkId) {
        Student student = resolveCurrentStudent();
        Homework homework = homeworkMapper.selectById(homeworkId);
        if (homework == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "作业不存在");
        }
        HomeworkSubmission submission = findSubmission(homeworkId, student.getId());
        if (submission == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "作业不存在");
        }
        return buildDetail(homework, submission);
    }

    /* ============================ 提交 ============================ */

    @Transactional
    public StudentHomeworkDetailVo submit(Long homeworkId, HomeworkSubmitRequest request) {
        Student student = resolveCurrentStudent();
        // 先锁定作业记录，与学生提交串行化教师关闭/发布状态，避免提交与关闭并发产生竞态
        Homework homework = homeworkMapper.selectOne(Wrappers.<Homework>lambdaQuery()
                .eq(Homework::getId, homeworkId)
                .last("FOR UPDATE"));
        if (homework == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "作业不存在");
        }
        HomeworkSubmission submission = findSubmissionForUpdate(homeworkId, student.getId());
        if (submission == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "作业不存在");
        }
        if (HomeworkStatus.CLOSED.name().equals(homework.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "作业已关闭，无法提交");
        }
        if (!HomeworkStatus.PUBLISHED.name().equals(homework.getStatus())) {
            throw new BusinessException(ResultCode.NOT_FOUND, "作业不存在");
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (homework.getDueAt() != null && !homework.getDueAt().isAfter(now)) {
            throw new BusinessException(ResultCode.CONFLICT, "作业已截止，无法提交");
        }
        if (!SubmissionStatus.PENDING_SUBMIT.name().equals(submission.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "作业已提交，不可重复提交");
        }

        List<HomeworkQuestion> links = loadHomeworkQuestions(homework.getId());
        Map<Long, HomeworkQuestion> linkByQuestion = links.stream()
                .collect(Collectors.toMap(HomeworkQuestion::getQuestionId, Function.identity(),
                        (first, second) -> first, LinkedHashMap::new));
        Map<Long, String> submittedByQuestion = new HashMap<>();
        for (HomeworkAnswerSubmitRequest item : request.answers()) {
            if (item == null || item.questionId() == null) {
                throw badRequest("answers: 题目 ID 不能为空");
            }
            if (!linkByQuestion.containsKey(item.questionId())) {
                throw badRequest("answers: 题目不属于当前作业");
            }
            if (submittedByQuestion.containsKey(item.questionId())) {
                throw badRequest("answers: 同一题目不能重复作答");
            }
            submittedByQuestion.put(item.questionId(),
                    item.answerContent() == null ? ANSWER_CONTENT_EMPTY : item.answerContent().trim());
        }

        for (HomeworkQuestion link : links) {
            HomeworkSubmissionAnswer answer = new HomeworkSubmissionAnswer();
            answer.setHomeworkId(homework.getId());
            answer.setSubmissionId(submission.getId());
            answer.setQuestionId(link.getQuestionId());
            answer.setQuestionVersionId(link.getQuestionVersionId());
            answer.setAnswerContent(submittedByQuestion.getOrDefault(link.getQuestionId(), ANSWER_CONTENT_EMPTY));
            homeworkSubmissionAnswerMapper.insert(answer);
        }

        submission.setStatus(SubmissionStatus.PENDING_GRADE.name());
        submission.setSubmittedAt(now);
        homeworkSubmissionMapper.updateById(submission);

        return buildDetail(homework, submission);
    }

    /* ============================ 视图组装 ============================ */

    private StudentHomeworkDetailVo buildDetail(Homework homework, HomeworkSubmission submission) {
        Subject subject = subjectMapper.selectById(homework.getSubjectId());
        List<HomeworkQuestion> links = loadHomeworkQuestions(homework.getId());
        List<StudentHomeworkQuestionVo> questions = buildStudentQuestionVos(links);
        boolean graded = SubmissionStatus.GRADED.name().equals(submission.getStatus());
        boolean submitted = !SubmissionStatus.PENDING_SUBMIT.name().equals(submission.getStatus());

        List<StudentSubmissionAnswerVo> answers = new ArrayList<>();
        if (submitted) {
            Map<Long, HomeworkSubmissionAnswer> answerByQuestion = homeworkSubmissionAnswerMapper.selectList(
                            Wrappers.<HomeworkSubmissionAnswer>lambdaQuery()
                                    .eq(HomeworkSubmissionAnswer::getSubmissionId, submission.getId()))
                    .stream()
                    .collect(Collectors.toMap(HomeworkSubmissionAnswer::getQuestionId, Function.identity(),
                            (first, second) -> first, LinkedHashMap::new));
            for (HomeworkQuestion link : links) {
                HomeworkSubmissionAnswer answer = answerByQuestion.get(link.getQuestionId());
                answers.add(new StudentSubmissionAnswerVo(
                        link.getQuestionId(),
                        answer == null ? ANSWER_CONTENT_EMPTY : answer.getAnswerContent(),
                        graded && answer != null ? answer.getScore() : null,
                        graded && answer != null ? answer.getComment() : null));
            }
        }

        StudentSubmissionVo submissionVo = new StudentSubmissionVo(
                submission.getId(),
                submission.getStatus(),
                submission.getSubmittedAt(),
                submission.getGradedAt(),
                graded ? submission.getTotalScore() : null,
                graded ? submission.getTeacherComment() : null,
                answers);

        return new StudentHomeworkDetailVo(
                homework.getId(),
                homework.getHomeworkCode(),
                homework.getTitle(),
                homework.getDescription(),
                homework.getSubjectId(),
                subject == null ? null : subject.getSubjectName(),
                homework.getStatus(),
                homework.getDueAt(),
                homework.getTotalScore(),
                links.size(),
                homework.getPublishedAt(),
                submissionVo,
                questions);
    }

    private List<StudentHomeworkQuestionVo> buildStudentQuestionVos(List<HomeworkQuestion> links) {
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

        List<StudentHomeworkQuestionVo> result = new ArrayList<>();
        for (HomeworkQuestion link : links) {
            Question question = questions.get(link.getQuestionId());
            QuestionVersion version = versions.get(link.getQuestionVersionId());
            result.add(new StudentHomeworkQuestionVo(
                    link.getQuestionId(),
                    question == null ? null : question.getQuestionCode(),
                    question == null ? null : question.getQuestionType(),
                    version == null ? null : version.getStem(),
                    version == null ? null : version.getDifficulty(),
                    version == null ? null : version.getGradeMin(),
                    version == null ? null : version.getGradeMax(),
                    points.getOrDefault(link.getQuestionVersionId(), List.of()),
                    options.getOrDefault(link.getQuestionVersionId(), List.of()),
                    link.getScore(),
                    link.getSortOrder()));
        }
        return result;
    }

    /* ============================ 身份与基础辅助 ============================ */

    /**
     * 通过当前登录用户 ID 解析学生档案，避免客户端伪造 studentId。
     */
    private Student resolveCurrentStudent() {
        Long userId = TenantContext.getUserId();
        if (userId == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "请先登录");
        }
        Student student = studentMapper.selectOne(Wrappers.<Student>lambdaQuery()
                .eq(Student::getUserId, userId)
                .last("LIMIT 1"));
        if (student == null) {
            throw new BusinessException(ResultCode.FORBIDDEN, "当前账号未关联学生档案，请联系管理员");
        }
        return student;
    }

    private HomeworkSubmission findSubmission(Long homeworkId, Long studentId) {
        return homeworkSubmissionMapper.selectOne(Wrappers.<HomeworkSubmission>lambdaQuery()
                .eq(HomeworkSubmission::getHomeworkId, homeworkId)
                .eq(HomeworkSubmission::getStudentId, studentId)
                .last("LIMIT 1"));
    }

    /**
     * 提交前锁定本人提交记录，避免并发重复提交插入重复作答或覆盖状态。
     */
    private HomeworkSubmission findSubmissionForUpdate(Long homeworkId, Long studentId) {
        return homeworkSubmissionMapper.selectOne(Wrappers.<HomeworkSubmission>lambdaQuery()
                .eq(HomeworkSubmission::getHomeworkId, homeworkId)
                .eq(HomeworkSubmission::getStudentId, studentId)
                .last("FOR UPDATE"));
    }

    private List<HomeworkQuestion> loadHomeworkQuestions(Long homeworkId) {
        return homeworkQuestionMapper.selectList(Wrappers.<HomeworkQuestion>lambdaQuery()
                .eq(HomeworkQuestion::getHomeworkId, homeworkId)
                .orderByAsc(HomeworkQuestion::getSortOrder)
                .orderByAsc(HomeworkQuestion::getId));
    }

    private boolean canSubmit(Homework homework, HomeworkSubmission submission, OffsetDateTime now) {
        if (!HomeworkStatus.PUBLISHED.name().equals(homework.getStatus())) {
            return false;
        }
        if (!SubmissionStatus.PENDING_SUBMIT.name().equals(submission.getStatus())) {
            return false;
        }
        return homework.getDueAt() == null || homework.getDueAt().isAfter(now);
    }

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

    private Map<Long, Subject> loadSubjects(Set<Long> subjectIds) {
        if (subjectIds.isEmpty()) {
            return Map.of();
        }
        return subjectMapper.selectBatchIds(subjectIds).stream()
                .collect(Collectors.toMap(Subject::getId, Function.identity()));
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

    private BusinessException badRequest(String message) {
        return new BusinessException(ResultCode.BAD_REQUEST, message);
    }
}
