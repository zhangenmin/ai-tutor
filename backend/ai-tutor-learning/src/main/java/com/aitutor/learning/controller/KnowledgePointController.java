package com.aitutor.learning.controller;

import com.aitutor.common.api.ApiResponse;
import com.aitutor.learning.dto.KnowledgePointCreateRequest;
import com.aitutor.learning.dto.KnowledgePointMoveRequest;
import com.aitutor.learning.dto.KnowledgePointSortRequest;
import com.aitutor.learning.dto.KnowledgePointTreeVo;
import com.aitutor.learning.dto.KnowledgePointUpdateRequest;
import com.aitutor.learning.dto.KnowledgePointVo;
import com.aitutor.learning.service.KnowledgePointService;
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
 * 知识点管理接口（租户隔离，需要登录）。
 */
@RestController
@RequestMapping("/api/knowledge-points")
@Tag(name = "知识点管理", description = "多级知识点树、移动、排序与删除保护，数据按当前登录租户自动隔离")
@SecurityRequirement(name = "bearerAuth")
public class KnowledgePointController {

    private final KnowledgePointService knowledgePointService;

    public KnowledgePointController(KnowledgePointService knowledgePointService) {
        this.knowledgePointService = knowledgePointService;
    }

    @GetMapping("/tree")
    @Operation(summary = "按科目查询知识点树", description = "支持按年级、状态、关键字过滤并保留命中节点的祖先链路")
    public ApiResponse<List<KnowledgePointTreeVo>> tree(
            @Parameter(description = "科目 ID（必须属于当前租户）") @RequestParam Long subjectId,
            @Parameter(description = "年级：1-12") @RequestParam(required = false) Integer grade,
            @Parameter(description = "状态：1 启用，0 停用") @RequestParam(required = false) Integer status,
            @Parameter(description = "关键字：知识点编码 / 名称 / 描述") @RequestParam(required = false) String keyword) {
        return ApiResponse.success(knowledgePointService.tree(subjectId, grade, status, keyword));
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询知识点详情")
    public ApiResponse<KnowledgePointVo> getById(@PathVariable Long id) {
        return ApiResponse.success(knowledgePointService.getById(id));
    }

    @GetMapping("/{id}/parent")
    @Operation(summary = "查询直接父级知识点", description = "根节点或父级不存在时成功响应不携带 data 字段")
    public ApiResponse<KnowledgePointVo> getParent(@PathVariable Long id) {
        return ApiResponse.success(knowledgePointService.getParent(id));
    }

    @GetMapping("/{id}/children")
    @Operation(summary = "查询直接子级知识点", description = "按排序值升序、ID 升序排列")
    public ApiResponse<List<KnowledgePointVo>> getChildren(@PathVariable Long id) {
        return ApiResponse.success(knowledgePointService.getChildren(id));
    }

    @PostMapping
    @Operation(summary = "新增知识点", description = "可新增根节点或子节点；科目与父节点必须属于当前租户且属于同一科目；编码租户内唯一")
    public ApiResponse<KnowledgePointVo> create(@Valid @RequestBody KnowledgePointCreateRequest request) {
        return ApiResponse.success(knowledgePointService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新知识点", description = "更新可编辑字段；所属科目与父节点不通过本接口修改，请使用移动接口")
    public ApiResponse<KnowledgePointVo> update(@PathVariable Long id,
                                                @Valid @RequestBody KnowledgePointUpdateRequest request) {
        return ApiResponse.success(knowledgePointService.update(id, request));
    }

    @PatchMapping("/{id}/sort")
    @Operation(summary = "调整知识点排序值")
    public ApiResponse<KnowledgePointVo> updateSort(@PathVariable Long id,
                                                    @Valid @RequestBody KnowledgePointSortRequest request) {
        return ApiResponse.success(knowledgePointService.updateSort(id, request));
    }

    @PatchMapping("/{id}/move")
    @Operation(summary = "移动知识点", description = "移动到同一科目下的其他父节点或根级；禁止移动到自身或其子孙节点下")
    public ApiResponse<KnowledgePointVo> move(@PathVariable Long id,
                                              @Valid @RequestBody KnowledgePointMoveRequest request) {
        return ApiResponse.success(knowledgePointService.move(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除知识点", description = "逻辑删除；存在子知识点或被题目等业务引用时返回 409")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        knowledgePointService.delete(id);
        return ApiResponse.success();
    }
}
