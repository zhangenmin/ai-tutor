package com.aitutor.learning.controller;

import com.aitutor.common.api.ApiResponse;
import com.aitutor.common.api.PageResponse;
import com.aitutor.learning.dto.WrongQuestionDetailVo;
import com.aitutor.learning.dto.WrongQuestionItemVo;
import com.aitutor.learning.dto.WrongQuestionMasteryRequest;
import com.aitutor.learning.dto.WrongQuestionReviewRequest;
import com.aitutor.learning.dto.WrongQuestionReviewVo;
import com.aitutor.learning.service.WrongQuestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/student/wrong-questions")
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "错题本（学生端）")
@SecurityRequirement(name = "bearerAuth")
public class StudentWrongQuestionController {

    private final WrongQuestionService service;

    public StudentWrongQuestionController(WrongQuestionService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "分页查询本人错题")
    public ApiResponse<PageResponse<WrongQuestionItemVo>> page(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long knowledgePointId,
            @RequestParam(required = false) String masteryStatus,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.success(service.pageMine(page, size, subjectId, knowledgePointId, masteryStatus, keyword));
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询本人错题详情")
    public ApiResponse<WrongQuestionDetailVo> detail(@PathVariable Long id) {
        return ApiResponse.success(service.getMine(id));
    }

    @GetMapping("/{id}/reviews")
    @Operation(summary = "分页查询本人复习历史")
    public ApiResponse<PageResponse<WrongQuestionReviewVo>> reviews(@PathVariable Long id,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return ApiResponse.success(service.pageMyReviews(id, page, size));
    }

    @PatchMapping("/{id}/mastery")
    @Operation(summary = "更新本人自评掌握状态")
    public ApiResponse<Void> mastery(@PathVariable Long id, @Valid @RequestBody WrongQuestionMasteryRequest request) {
        service.updateMastery(id, request);
        return ApiResponse.success();
    }

    @PostMapping("/{id}/reviews")
    @Operation(summary = "记录复习并更新自评掌握状态")
    public ApiResponse<WrongQuestionReviewVo> review(@PathVariable Long id,
            @Valid @RequestBody WrongQuestionReviewRequest request) {
        return ApiResponse.success(service.addReview(id, request));
    }
}
