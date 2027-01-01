package com.aitutor.learning.service;

import com.aitutor.common.api.ResultCode;
import com.aitutor.common.exception.BusinessException;
import com.aitutor.common.tenant.TenantContext;
import com.aitutor.learning.dto.KnowledgePointCreateRequest;
import com.aitutor.learning.dto.KnowledgePointMoveRequest;
import com.aitutor.learning.dto.KnowledgePointSortRequest;
import com.aitutor.learning.dto.KnowledgePointTreeVo;
import com.aitutor.learning.dto.KnowledgePointUpdateRequest;
import com.aitutor.learning.dto.KnowledgePointVo;
import com.aitutor.learning.entity.KnowledgePoint;
import com.aitutor.learning.entity.Subject;
import com.aitutor.learning.mapper.KnowledgePointMapper;
import com.aitutor.learning.mapper.SubjectMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 知识点服务：多级树形结构维护、租户隔离、循环父子关系防护与删除保护。
 */
@Service
public class KnowledgePointService {

    private static final int DEFAULT_DIFFICULTY = 2;
    private static final int DEFAULT_STATUS = 1;
    private static final int SORT_STEP = 10;
    private static final int STATUS_ENABLED = 1;

    private final KnowledgePointMapper knowledgePointMapper;
    private final SubjectMapper subjectMapper;
    private final ObjectProvider<KnowledgePointReferenceGuard> referenceGuards;

    public KnowledgePointService(KnowledgePointMapper knowledgePointMapper,
                                 SubjectMapper subjectMapper,
                                 ObjectProvider<KnowledgePointReferenceGuard> referenceGuards) {
        this.knowledgePointMapper = knowledgePointMapper;
        this.subjectMapper = subjectMapper;
        this.referenceGuards = referenceGuards;
    }

    /**
     * 树形查询：按科目加载全部知识点并组装为多级树。
     * <p>年级、状态、关键字过滤会保留命中节点的祖先链路，避免树结构断裂。
     */
    @Transactional(readOnly = true)
    public List<KnowledgePointTreeVo> tree(Long subjectId, Integer grade, Integer status, String keyword) {
        requireSubject(subjectId);
        validateGradeQuery(grade);
        validateStatusQuery(status);
        String trimmedKeyword = trimToNull(keyword);

        List<KnowledgePoint> points = knowledgePointMapper.selectList(Wrappers.<KnowledgePoint>lambdaQuery()
                .eq(KnowledgePoint::getSubjectId, subjectId)
                .orderByAsc(KnowledgePoint::getSortOrder)
                .orderByAsc(KnowledgePoint::getId));

        Set<Long> pointIds = new HashSet<>();
        for (KnowledgePoint point : points) {
            pointIds.add(point.getId());
        }

        Map<Long, List<KnowledgePoint>> childrenByParent = new LinkedHashMap<>();
        List<KnowledgePoint> roots = new ArrayList<>();
        for (KnowledgePoint point : points) {
            Long parentId = point.getParentId();
            if (parentId == null || !pointIds.contains(parentId)) {
                roots.add(point);
            } else {
                childrenByParent.computeIfAbsent(parentId, key -> new ArrayList<>()).add(point);
            }
        }

        List<KnowledgePointTreeVo> result = new ArrayList<>();
        for (KnowledgePoint root : roots) {
            KnowledgePointTreeVo node = buildNode(
                    root, childrenByParent, new HashSet<>(), grade, status, trimmedKeyword);
            if (node != null) {
                result.add(node);
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public KnowledgePointVo getById(Long id) {
        return KnowledgePointVo.from(requireExisting(id));
    }

    /**
     * 查询直接父级；根节点返回 null（统一响应中省略 data 字段）。
     */
    @Transactional(readOnly = true)
    public KnowledgePointVo getParent(Long id) {
        KnowledgePoint point = requireExisting(id);
        if (point.getParentId() == null) {
            return null;
        }
        KnowledgePoint parent = knowledgePointMapper.selectById(point.getParentId());
        return parent == null ? null : KnowledgePointVo.from(parent);
    }

    /**
     * 查询直接子级，按排序值升序、ID 升序排列。
     */
    @Transactional(readOnly = true)
    public List<KnowledgePointVo> getChildren(Long id) {
        requireExisting(id);
        return knowledgePointMapper.selectList(Wrappers.<KnowledgePoint>lambdaQuery()
                        .eq(KnowledgePoint::getParentId, id)
                        .orderByAsc(KnowledgePoint::getSortOrder)
                        .orderByAsc(KnowledgePoint::getId))
                .stream()
                .map(KnowledgePointVo::from)
                .toList();
    }

    @Transactional
    public KnowledgePointVo create(KnowledgePointCreateRequest request) {
        Subject subject = requireSubject(request.subjectId());
        Long parentId = request.parentId();
        if (parentId != null) {
            KnowledgePoint parent = knowledgePointMapper.selectById(parentId);
            if (parent == null) {
                throw new BusinessException(ResultCode.NOT_FOUND, "父知识点不存在");
            }
            if (!parent.getSubjectId().equals(subject.getId())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "父知识点不属于当前科目");
            }
        }

        validateGradeRange(subject, request.gradeMin(), request.gradeMax());
        String pointCode = request.pointCode().trim();
        ensurePointCodeUnique(pointCode, null);

        KnowledgePoint point = new KnowledgePoint();
        point.setSubjectId(subject.getId());
        point.setParentId(parentId);
        point.setPointCode(pointCode);
        point.setPointName(request.pointName().trim());
        point.setDescription(trimToNull(request.description()));
        point.setGradeMin(request.gradeMin());
        point.setGradeMax(request.gradeMax());
        point.setDifficulty(request.difficulty() == null ? DEFAULT_DIFFICULTY : request.difficulty());
        point.setSortOrder(request.sortOrder() == null
                ? nextSortOrder(subject.getId(), parentId, null)
                : request.sortOrder());
        point.setStatus(request.status() == null ? DEFAULT_STATUS : request.status());

        knowledgePointMapper.insert(point);
        return getById(point.getId());
    }

    @Transactional
    public KnowledgePointVo update(Long id, KnowledgePointUpdateRequest request) {
        KnowledgePoint point = requireExisting(id);
        Subject subject = requireSubject(point.getSubjectId());
        validateGradeRange(subject, request.gradeMin(), request.gradeMax());

        String pointCode = request.pointCode().trim();
        if (!pointCode.equals(point.getPointCode())) {
            ensurePointCodeUnique(pointCode, id);
            point.setPointCode(pointCode);
        }
        point.setPointName(request.pointName().trim());
        point.setDescription(trimToNull(request.description()));
        point.setGradeMin(request.gradeMin());
        point.setGradeMax(request.gradeMax());
        if (request.difficulty() != null) {
            point.setDifficulty(request.difficulty());
        }
        if (request.sortOrder() != null) {
            point.setSortOrder(request.sortOrder());
        }
        if (request.status() != null) {
            point.setStatus(request.status());
        }

        knowledgePointMapper.updateById(point);
        return getById(id);
    }

    @Transactional
    public KnowledgePointVo updateSort(Long id, KnowledgePointSortRequest request) {
        KnowledgePoint point = requireExisting(id);
        point.setSortOrder(request.sortOrder());
        knowledgePointMapper.updateById(point);
        return getById(id);
    }

    /**
     * 移动知识点：支持移动到同一科目下的其他父节点或根级，禁止移动到自身或子孙节点下。
     */
    @Transactional
    public KnowledgePointVo move(Long id, KnowledgePointMoveRequest request) {
        KnowledgePoint point = requireExisting(id);
        Long targetParentId = request.parentId();

        if (targetParentId != null) {
            if (targetParentId.equals(id)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "不能将知识点移动到自身或其子节点下");
            }
            KnowledgePoint targetParent = knowledgePointMapper.selectById(targetParentId);
            if (targetParent == null) {
                throw new BusinessException(ResultCode.NOT_FOUND, "目标父知识点不存在");
            }
            if (!targetParent.getSubjectId().equals(point.getSubjectId())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "目标父知识点不属于当前科目");
            }
            ensureNotDescendant(point, targetParent);
        }

        int sortOrder = request.sortOrder() == null
                ? nextSortOrder(point.getSubjectId(), targetParentId, id)
                : request.sortOrder();
        point.setParentId(targetParentId);
        point.setSortOrder(sortOrder);
        knowledgePointMapper.updateById(point);
        return getById(id);
    }

    @Transactional
    public void delete(Long id) {
        requireExisting(id);
        Long childCount = knowledgePointMapper.selectCount(Wrappers.<KnowledgePoint>lambdaQuery()
                .eq(KnowledgePoint::getParentId, id));
        if (childCount != null && childCount > 0) {
            throw new BusinessException(ResultCode.CONFLICT, "该知识点下存在子知识点，无法删除");
        }

        Long tenantId = TenantContext.getRequiredTenantId();
        for (KnowledgePointReferenceGuard guard : referenceGuards.orderedStream().toList()) {
            if (guard.countReferences(tenantId, id) > 0) {
                throw new BusinessException(ResultCode.CONFLICT,
                        "知识点已被" + guard.referenceName() + "引用，无法删除");
            }
        }

        int affected = knowledgePointMapper.deleteById(id);
        if (affected == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "知识点不存在或已被删除");
        }
    }

    private KnowledgePointTreeVo buildNode(KnowledgePoint point,
                                           Map<Long, List<KnowledgePoint>> childrenByParent,
                                           Set<Long> path,
                                           Integer grade,
                                           Integer status,
                                           String keyword) {
        // 防御性检测历史脏数据中的环，避免递归栈溢出
        if (!path.add(point.getId())) {
            return null;
        }
        List<KnowledgePointTreeVo> keptChildren = new ArrayList<>();
        for (KnowledgePoint child : childrenByParent.getOrDefault(point.getId(), List.of())) {
            KnowledgePointTreeVo childNode = buildNode(child, childrenByParent, path, grade, status, keyword);
            if (childNode != null) {
                keptChildren.add(childNode);
            }
        }
        path.remove(point.getId());

        boolean matches = matches(point, grade, status, keyword);
        if (!matches && keptChildren.isEmpty()) {
            return null;
        }
        return KnowledgePointTreeVo.from(point, keptChildren);
    }

    private boolean matches(KnowledgePoint point, Integer grade, Integer status, String keyword) {
        if (status != null && !status.equals(point.getStatus())) {
            return false;
        }
        if (grade != null
                && (point.getGradeMin() == null || point.getGradeMax() == null
                || grade < point.getGradeMin() || grade > point.getGradeMax())) {
            return false;
        }
        if (keyword != null) {
            String lower = keyword.toLowerCase(Locale.ROOT);
            boolean hitName = point.getPointName() != null
                    && point.getPointName().toLowerCase(Locale.ROOT).contains(lower);
            boolean hitCode = point.getPointCode() != null
                    && point.getPointCode().toLowerCase(Locale.ROOT).contains(lower);
            boolean hitDescription = point.getDescription() != null
                    && point.getDescription().toLowerCase(Locale.ROOT).contains(lower);
            return hitName || hitCode || hitDescription;
        }
        return true;
    }

    /**
     * 从目标父节点向上回溯祖先链；若遇到当前节点，说明目标父节点是其子孙，会形成环。
     */
    private void ensureNotDescendant(KnowledgePoint point, KnowledgePoint targetParent) {
        KnowledgePoint cursor = targetParent;
        Set<Long> visited = new HashSet<>();
        while (cursor != null) {
            if (point.getId().equals(cursor.getId())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "不能将知识点移动到自身或其子节点下");
            }
            if (!visited.add(cursor.getId()) || cursor.getParentId() == null) {
                break;
            }
            cursor = knowledgePointMapper.selectById(cursor.getParentId());
        }
    }

    private int nextSortOrder(Long subjectId, Long parentId, Long excludeId) {
        LambdaQueryWrapper<KnowledgePoint> wrapper = Wrappers.<KnowledgePoint>lambdaQuery()
                .eq(KnowledgePoint::getSubjectId, subjectId)
                .isNull(parentId == null, KnowledgePoint::getParentId)
                .eq(parentId != null, KnowledgePoint::getParentId, parentId)
                .ne(excludeId != null, KnowledgePoint::getId, excludeId);
        List<KnowledgePoint> siblings = knowledgePointMapper.selectList(wrapper);
        int max = 0;
        for (KnowledgePoint sibling : siblings) {
            if (sibling.getSortOrder() != null && sibling.getSortOrder() > max) {
                max = sibling.getSortOrder();
            }
        }
        return max + SORT_STEP;
    }

    private Subject requireSubject(Long subjectId) {
        if (subjectId == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "所属科目不能为空");
        }
        Subject subject = subjectMapper.selectById(subjectId);
        if (subject == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "科目不存在");
        }
        return subject;
    }

    private KnowledgePoint requireExisting(Long id) {
        KnowledgePoint point = knowledgePointMapper.selectById(id);
        if (point == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "知识点不存在");
        }
        return point;
    }

    private void ensurePointCodeUnique(String pointCode, Long excludeId) {
        LambdaQueryWrapper<KnowledgePoint> wrapper = Wrappers.<KnowledgePoint>lambdaQuery()
                .eq(KnowledgePoint::getPointCode, pointCode)
                .ne(excludeId != null, KnowledgePoint::getId, excludeId);
        if (knowledgePointMapper.selectCount(wrapper) > 0) {
            throw new BusinessException(ResultCode.CONFLICT, "知识点编码已存在：" + pointCode);
        }
    }

    private void validateGradeRange(Subject subject, Integer gradeMin, Integer gradeMax) {
        if (gradeMin > gradeMax) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "最低年级不能大于最高年级");
        }
        if (gradeMin < subject.getGradeMin() || gradeMax > subject.getGradeMax()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                    "知识点年级范围必须在所属科目范围内（"
                            + subject.getGradeMin() + "-" + subject.getGradeMax() + "）");
        }
    }

    private void validateGradeQuery(Integer grade) {
        if (grade != null && (grade < 1 || grade > 12)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "年级取值只能为 1-12");
        }
    }

    private void validateStatusQuery(Integer status) {
        if (status != null && status != 0 && status != STATUS_ENABLED) {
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
