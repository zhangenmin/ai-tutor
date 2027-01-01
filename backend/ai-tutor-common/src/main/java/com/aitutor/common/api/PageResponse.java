package com.aitutor.common.api;

import java.util.List;

/**
 * 统一分页响应结构。
 *
 * @param records 当前页数据
 * @param total   总记录数
 * @param page    当前页码（从 1 开始）
 * @param size    每页条数
 */
public record PageResponse<T>(List<T> records, long total, long page, long size) {

    public static <T> PageResponse<T> of(List<T> records, long total, long page, long size) {
        return new PageResponse<>(records == null ? List.of() : records, total, page, size);
    }
}
