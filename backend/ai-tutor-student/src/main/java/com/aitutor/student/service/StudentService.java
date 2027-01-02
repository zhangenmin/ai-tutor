package com.aitutor.student.service;

import com.aitutor.common.api.PageResponse;
import com.aitutor.common.api.ResultCode;
import com.aitutor.common.exception.BusinessException;
import com.aitutor.common.tenant.TenantContext;
import com.aitutor.student.dto.StudentRequest;
import com.aitutor.student.dto.StudentVo;
import com.aitutor.student.entity.Student;
import com.aitutor.student.mapper.StudentMapper;
import com.aitutor.system.entity.SysUser;
import com.aitutor.system.mapper.SysUserMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 学生档案服务。
 * <p>所有数据访问均依赖 MyBatis-Plus 租户拦截器完成租户隔离：
 * 当前登录用户只能查询、修改、删除自己租户下的学生。
 */
@Service
public class StudentService {

    private static final long MAX_PAGE_SIZE = 100L;
    private static final int DEFAULT_GENDER = 0;
    private static final int STATUS_ACTIVE = 1;

    private static final String ROLE_STUDENT = "STUDENT";

    private final StudentMapper studentMapper;
    private final SysUserMapper sysUserMapper;

    public StudentService(StudentMapper studentMapper, SysUserMapper sysUserMapper) {
        this.studentMapper = studentMapper;
        this.sysUserMapper = sysUserMapper;
    }

    public Student resolveCurrentStudent() {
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

    @Transactional(readOnly = true)
    public PageResponse<StudentVo> page(long page, long size, String keyword, String grade, Integer status) {
        long current = Math.max(page, 1);
        long pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        String trimmedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        String trimmedGrade = StringUtils.hasText(grade) ? grade.trim() : null;

        LambdaQueryWrapper<Student> wrapper = Wrappers.<Student>lambdaQuery()
                .eq(status != null, Student::getStatus, status)
                .eq(trimmedGrade != null, Student::getGrade, trimmedGrade)
                .and(trimmedKeyword != null, w -> w
                        .like(Student::getName, trimmedKeyword)
                        .or().like(Student::getStudentNo, trimmedKeyword)
                        .or().like(Student::getGuardianPhone, trimmedKeyword))
                .orderByDesc(Student::getCreatedAt)
                .orderByDesc(Student::getId);

        Page<Student> result = studentMapper.selectPage(Page.of(current, pageSize), wrapper);
        List<StudentVo> records = result.getRecords().stream().map(StudentVo::from).toList();
        return PageResponse.of(records, result.getTotal(), current, pageSize);
    }

    @Transactional(readOnly = true)
    public StudentVo getById(Long id) {
        return StudentVo.from(requireExisting(id));
    }

    @Transactional
    public StudentVo create(StudentRequest request) {
        String studentNo = request.studentNo().trim();
        ensureStudentNoUnique(studentNo, null);

        Student student = new Student();
        student.setStudentNo(studentNo);
        applyRequest(student, request);
        student.setUserId(resolveLinkedUserId(request.userId(), null));
        student.setGender(request.gender() == null ? DEFAULT_GENDER : request.gender());
        student.setStatus(request.status() == null ? STATUS_ACTIVE : request.status());

        studentMapper.insert(student);
        return getById(student.getId());
    }

    @Transactional
    public StudentVo update(Long id, StudentRequest request) {
        Student student = requireExisting(id);
        String studentNo = request.studentNo().trim();
        if (!studentNo.equals(student.getStudentNo())) {
            ensureStudentNoUnique(studentNo, id);
            student.setStudentNo(studentNo);
        }
        applyRequest(student, request);
        student.setUserId(resolveLinkedUserId(request.userId(), id));
        if (request.gender() != null) {
            student.setGender(request.gender());
        }
        if (request.status() != null) {
            student.setStatus(request.status());
        }

        studentMapper.updateById(student);
        return getById(id);
    }

    @Transactional
    public void delete(Long id) {
        requireExisting(id);
        int affected = studentMapper.deleteById(id);
        if (affected == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "学生不存在或已被删除");
        }
    }

    private Student requireExisting(Long id) {
        Student student = studentMapper.selectById(id);
        if (student == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "学生不存在");
        }
        return student;
    }

    private void ensureStudentNoUnique(String studentNo, Long excludeId) {
        LambdaQueryWrapper<Student> wrapper = Wrappers.<Student>lambdaQuery()
                .eq(Student::getStudentNo, studentNo)
                .ne(excludeId != null, Student::getId, excludeId);
        if (studentMapper.selectCount(wrapper) > 0) {
            throw new BusinessException(ResultCode.CONFLICT, "学号已存在：" + studentNo);
        }
    }

    /**
     * 校验并解析学生档案关联的登录账号：必须为同租户（租户拦截器保证）、STUDENT 角色且未被其他档案占用。
     * 传空表示解绑。
     */
    private Long resolveLinkedUserId(Long userId, Long excludeStudentId) {
        if (userId == null) {
            return null;
        }
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "userId: 关联账号不存在或不属于当前租户");
        }
        if (!ROLE_STUDENT.equals(user.getRoleCode())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "userId: 仅可关联学生角色账号");
        }
        if (user.getStatus() == null || user.getStatus() != STATUS_ACTIVE) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "userId: 关联账号已停用");
        }
        LambdaQueryWrapper<Student> wrapper = Wrappers.<Student>lambdaQuery()
                .eq(Student::getUserId, userId)
                .ne(excludeStudentId != null, Student::getId, excludeStudentId);
        if (studentMapper.selectCount(wrapper) > 0) {
            throw new BusinessException(ResultCode.CONFLICT, "该账号已关联其他学生档案");
        }
        return userId;
    }

    private void applyRequest(Student student, StudentRequest request) {
        student.setName(request.name().trim());
        student.setNickname(trimToNull(request.nickname()));
        student.setBirthDate(request.birthDate());
        student.setGrade(trimToNull(request.grade()));
        student.setSchool(trimToNull(request.school()));
        student.setAvatarUrl(trimToNull(request.avatarUrl()));
        student.setGuardianName(trimToNull(request.guardianName()));
        student.setGuardianPhone(trimToNull(request.guardianPhone()));
        student.setRemark(trimToNull(request.remark()));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
