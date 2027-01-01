package com.aitutor.learning.controller;

import com.aitutor.common.api.ApiResponse;
import com.aitutor.common.api.PageResponse;
import com.aitutor.learning.dto.SubjectRequest;
import com.aitutor.learning.dto.SubjectStatusRequest;
import com.aitutor.learning.dto.SubjectVo;
import com.aitutor.learning.service.SubjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 科目管理接口（租户隔离，需要登录）。
 */
@RestController
@RequestMapping("/api/subjects")
@Tag(name = "科目管理", description = "科目 CRUD、启停与按学段/年级筛选，数据按当前登录租户自动隔离")
@SecurityRequirement(name = "bearerAuth")
public class SubjectController {

    private final SubjectService subjectService;

    public SubjectController(SubjectService subjectService) {
        this.subjectService = subjectService;
    }

    @GetMapping
    @Operation(summary = "分页查询科目列表", description = "支持按关键字、学段、年级（命中 grade_min..grade_max 区间）、状态筛选；每页最多 100 条")
    public ApiResponse<PageResponse<SubjectVo>> page(
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") long page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10") long size,
            @Parameter(description = "关键字：科目编码 / 科目名称 / 描述") @RequestParam(required = false) String keyword,
            @Parameter(description = "学段：PRIMARY / JUNIOR / SENIOR") @RequestParam(required = false) String educationStage,
            @Parameter(description = "年级：1-12，筛选适用区间包含该年级的科目") @RequestParam(required = false) Integer grade,
            @Parameter(description = "状态：1 启用，0 停用") @RequestParam(required = false) Integer status) {
        return ApiResponse.success(subjectService.page(page, size, keyword, educationStage, grade, status));
    }

    @GetMapping("/options")
    @Operation(summary = "查询启用科目选项", description = "返回当前租户全部启用科目，按最低年级与 ID 升序排列，供知识点页面下拉选择")
    public ApiResponse<List<SubjectVo>> options() {
        return ApiResponse.success(subjectService.listActiveOptions());
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询科目详情")
    public ApiResponse<SubjectVo> getById(@PathVariable Long id) {
        return ApiResponse.success(subjectService.getById(id));
    }

    @PostMapping
    @Operation(summary = "新增科目", description = "科目编码在当前租户内唯一；学段须与年级范围匹配；tenant_id 与审计字段由框架自动填充")
    public ApiResponse<SubjectVo> create(@Valid @RequestBody SubjectRequest request) {
        return ApiResponse.success(subjectService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新科目", description = "全量更新可编辑字段；可选字段描述传空值时会被清空，状态为空时保持原值")
    public ApiResponse<SubjectVo> update(@PathVariable Long id, @Valid @RequestBody SubjectRequest request) {
        return ApiResponse.success(subjectService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "启用/停用科目")
    public ApiResponse<SubjectVo> updateStatus(@PathVariable Long id,
                                               @Valid @RequestBody SubjectStatusRequest request) {
        return ApiResponse.success(subjectService.updateStatus(id, request.status()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除科目", description = "逻辑删除（deleted = 1）；若科目下仍存在知识点则返回 409")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        subjectService.delete(id);
        return ApiResponse.success();
    }
}
