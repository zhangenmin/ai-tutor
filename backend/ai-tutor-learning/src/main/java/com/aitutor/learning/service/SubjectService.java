package com.aitutor.learning.service;

import com.aitutor.common.api.PageResponse;
import com.aitutor.common.api.ResultCode;
import com.aitutor.common.exception.BusinessException;
import com.aitutor.learning.dto.SubjectRequest;
import com.aitutor.learning.dto.SubjectVo;
import com.aitutor.learning.entity.KnowledgePoint;
import com.aitutor.learning.entity.Subject;
import com.aitutor.learning.mapper.KnowledgePointMapper;
import com.aitutor.learning.mapper.SubjectMapper;
import com.aitutor.learning.model.EducationStage;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 科目服务。
 * <p>所有数据访问均依赖 MyBatis-Plus 租户拦截器完成租户隔离：
 * 当前登录用户只能查询、修改、删除自己租户下的科目。
 */
@Service
public class SubjectService {

    private static final long MAX_PAGE_SIZE = 100L;
    private static final int DEFAULT_STATUS = 1;
    private static final int STATUS_DISABLED = 0;
    private static final int STATUS_ENABLED = 1;

    private final SubjectMapper subjectMapper;
    private final KnowledgePointMapper knowledgePointMapper;

    public SubjectService(SubjectMapper subjectMapper, KnowledgePointMapper knowledgePointMapper) {
        this.subjectMapper = subjectMapper;
        this.knowledgePointMapper = knowledgePointMapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<SubjectVo> page(long page, long size, String keyword, String educationStage,
                                        Integer grade, Integer status) {
        long current = Math.max(page, 1);
        long pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        String trimmedKeyword = trimToNull(keyword);
        String normalizedStage = normalizeStageFilter(educationStage);
        validateGradeQuery(grade);
        validateStatusQuery(status);

        LambdaQueryWrapper<Subject> wrapper = Wrappers.<Subject>lambdaQuery()
                .eq(normalizedStage != null, Subject::getEducationStage, normalizedStage)
                .le(grade != null, Subject::getGradeMin, grade)
                .ge(grade != null, Subject::getGradeMax, grade)
                .eq(status != null, Subject::getStatus, status)
                .and(trimmedKeyword != null, w -> w
                        .like(Subject::getSubjectCode, trimmedKeyword)
                        .or().like(Subject::getSubjectName, trimmedKeyword)
                        .or().like(Subject::getDescription, trimmedKeyword))
                .orderByDesc(Subject::getCreatedAt)
                .orderByDesc(Subject::getId);

        Page<Subject> result = subjectMapper.selectPage(Page.of(current, pageSize), wrapper);
        List<SubjectVo> records = result.getRecords().stream().map(SubjectVo::from).toList();
        return PageResponse.of(records, result.getTotal(), current, pageSize);
    }

    /**
     * 查询当前租户所有启用科目，供知识点页面的科目下拉使用。
     */
    @Transactional(readOnly = true)
    public List<SubjectVo> listActiveOptions() {
        List<Subject> subjects = subjectMapper.selectList(Wrappers.<Subject>lambdaQuery()
                .eq(Subject::getStatus, STATUS_ENABLED)
                .orderByAsc(Subject::getGradeMin)
                .orderByAsc(Subject::getId));
        return subjects.stream().map(SubjectVo::from).toList();
    }

    @Transactional(readOnly = true)
    public SubjectVo getById(Long id) {
        return SubjectVo.from(requireExisting(id));
    }

    @Transactional
    public SubjectVo create(SubjectRequest request) {
        String subjectCode = request.subjectCode().trim();
        validateStageAndGrades(request.educationStage(), request.gradeMin(), request.gradeMax());
        ensureSubjectCodeUnique(subjectCode, null);

        Subject subject = new Subject();
        subject.setSubjectCode(subjectCode);
        applyRequest(subject, request);
        subject.setStatus(request.status() == null ? DEFAULT_STATUS : request.status());

        subjectMapper.insert(subject);
        return getById(subject.getId());
    }

    @Transactional
    public SubjectVo update(Long id, SubjectRequest request) {
        Subject subject = requireExisting(id);
        String subjectCode = request.subjectCode().trim();
        validateStageAndGrades(request.educationStage(), request.gradeMin(), request.gradeMax());
        if (!subjectCode.equals(subject.getSubjectCode())) {
            ensureSubjectCodeUnique(subjectCode, id);
            subject.setSubjectCode(subjectCode);
        }
        applyRequest(subject, request);
        if (request.status() != null) {
            subject.setStatus(request.status());
        }

        subjectMapper.updateById(subject);
        return getById(id);
    }

    @Transactional
    public SubjectVo updateStatus(Long id, Integer status) {
        Subject subject = requireExisting(id);
        validateStatusQuery(status);
        subject.setStatus(status);
        subjectMapper.updateById(subject);
        return getById(id);
    }

    @Transactional
    public void delete(Long id) {
        requireExisting(id);
        Long knowledgePointCount = knowledgePointMapper.selectCount(Wrappers.<KnowledgePoint>lambdaQuery()
                .eq(KnowledgePoint::getSubjectId, id));
        if (knowledgePointCount != null && knowledgePointCount > 0) {
            throw new BusinessException(ResultCode.CONFLICT, "科目下存在知识点，无法删除");
        }
        int affected = subjectMapper.deleteById(id);
        if (affected == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "科目不存在或已被删除");
        }
    }

    private Subject requireExisting(Long id) {
        Subject subject = subjectMapper.selectById(id);
        if (subject == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "科目不存在");
        }
        return subject;
    }

    private void ensureSubjectCodeUnique(String subjectCode, Long excludeId) {
        LambdaQueryWrapper<Subject> wrapper = Wrappers.<Subject>lambdaQuery()
                .eq(Subject::getSubjectCode, subjectCode)
                .ne(excludeId != null, Subject::getId, excludeId);
        if (subjectMapper.selectCount(wrapper) > 0) {
            throw new BusinessException(ResultCode.CONFLICT, "科目编码已存在：" + subjectCode);
        }
    }

    private void validateStageAndGrades(String educationStage, Integer gradeMin, Integer gradeMax) {
        EducationStage stage = EducationStage.fromCode(educationStage)
                .orElseThrow(() -> new BusinessException(ResultCode.BAD_REQUEST,
                        "学段取值只能为 PRIMARY/JUNIOR/SENIOR"));
        if (gradeMin > gradeMax) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "最低年级不能大于最高年级");
        }
        if (gradeMin < stage.getMinGrade() || gradeMax > stage.getMaxGrade()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                    "学段不匹配：" + stage.getLabel() + "年级范围为 "
                            + stage.getMinGrade() + "-" + stage.getMaxGrade());
        }
    }

    private void applyRequest(Subject subject, SubjectRequest request) {
        subject.setSubjectName(request.subjectName().trim());
        subject.setEducationStage(request.educationStage().trim());
        subject.setGradeMin(request.gradeMin());
        subject.setGradeMax(request.gradeMax());
        subject.setDescription(trimToNull(request.description()));
    }

    private String normalizeStageFilter(String educationStage) {
        if (!StringUtils.hasText(educationStage)) {
            return null;
        }
        return EducationStage.fromCode(educationStage)
                .map(EducationStage::getCode)
                .orElseThrow(() -> new BusinessException(ResultCode.BAD_REQUEST,
                        "学段参数只能为 PRIMARY/JUNIOR/SENIOR"));
    }

    private void validateGradeQuery(Integer grade) {
        if (grade != null && (grade < 1 || grade > 12)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "年级取值只能为 1-12");
        }
    }

    private void validateStatusQuery(Integer status) {
        if (status != null && status != STATUS_ENABLED && status != STATUS_DISABLED) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "状态取值只能为 0/1");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
