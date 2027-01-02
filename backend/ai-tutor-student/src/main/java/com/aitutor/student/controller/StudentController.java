package com.aitutor.student.controller;

import com.aitutor.common.api.ApiResponse;
import com.aitutor.common.api.PageResponse;
import com.aitutor.student.dto.StudentRequest;
import com.aitutor.student.dto.StudentVo;
import com.aitutor.student.service.StudentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生档案接口（租户隔离，需要登录）。
 */
@RestController
@RequestMapping("/api/students")
@PreAuthorize("hasAnyRole('TENANT_ADMIN', 'TEACHER')")
@Tag(name = "学生档案", description = "学生档案基础 CRUD，数据按当前登录租户自动隔离")
@SecurityRequirement(name = "bearerAuth")
public class StudentController {

    private final StudentService studentService;

    public StudentController(StudentService studentService) {
        this.studentService = studentService;
    }

    @GetMapping
    @Operation(summary = "分页查询学生列表", description = "支持按姓名/学号/监护人电话关键字、年级、状态筛选；每页最多 100 条")
    public ApiResponse<PageResponse<StudentVo>> page(
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") long page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10") long size,
            @Parameter(description = "关键字：姓名 / 学号 / 监护人电话") @RequestParam(required = false) String keyword,
            @Parameter(description = "年级") @RequestParam(required = false) String grade,
            @Parameter(description = "状态：1 在读，0 归档") @RequestParam(required = false) Integer status) {
        return ApiResponse.success(studentService.page(page, size, keyword, grade, status));
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询学生详情")
    public ApiResponse<StudentVo> getById(@PathVariable Long id) {
        return ApiResponse.success(studentService.getById(id));
    }

    @PostMapping
    @Operation(summary = "新增学生档案", description = "学号在当前租户内唯一；tenant_id 与审计字段由框架自动填充")
    public ApiResponse<StudentVo> create(@Valid @RequestBody StudentRequest request) {
        return ApiResponse.success(studentService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新学生档案", description = "全量更新可编辑字段；可选字段传空值时将被清空")
    public ApiResponse<StudentVo> update(@PathVariable Long id, @Valid @RequestBody StudentRequest request) {
        return ApiResponse.success(studentService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除学生档案", description = "逻辑删除（deleted = 1），不会物理删除数据")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        studentService.delete(id);
        return ApiResponse.success();
    }
}
