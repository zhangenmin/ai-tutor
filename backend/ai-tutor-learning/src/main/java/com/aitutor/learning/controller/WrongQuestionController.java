package com.aitutor.learning.controller;

import com.aitutor.common.api.ApiResponse;
import com.aitutor.common.api.PageResponse;
import com.aitutor.learning.dto.WrongQuestionDetailVo;
import com.aitutor.learning.dto.WrongQuestionItemVo;
import com.aitutor.learning.dto.WrongQuestionReviewVo;
import com.aitutor.learning.service.WrongQuestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/wrong-questions")
@PreAuthorize("hasAnyRole('TENANT_ADMIN', 'TEACHER')")
@Tag(name = "错题本（教师端）")
@SecurityRequirement(name = "bearerAuth")
public class WrongQuestionController {

    private final WrongQuestionService service;

    public WrongQuestionController(WrongQuestionService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "分页查询本租户学生错题")
    public ApiResponse<PageResponse<WrongQuestionItemVo>> page(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long knowledgePointId,
            @RequestParam(required = false) String masteryStatus,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.success(service.pageForTeacher(page, size, studentId, subjectId, knowledgePointId,
                masteryStatus, keyword));
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询本租户错题详情")
    public ApiResponse<WrongQuestionDetailVo> detail(@PathVariable Long id) {
        return ApiResponse.success(service.getForTeacher(id));
    }

    @GetMapping("/{id}/reviews")
    @Operation(summary = "分页查询本租户错题复习历史")
    public ApiResponse<PageResponse<WrongQuestionReviewVo>> reviews(@PathVariable Long id,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return ApiResponse.success(service.pageReviewsForTeacher(id, page, size));
    }
}
