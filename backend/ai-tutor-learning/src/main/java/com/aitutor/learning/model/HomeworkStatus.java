package com.aitutor.learning.model;

/**
 * 作业状态：草稿、已发布、已关闭。
 * <p>草稿可编辑；发布后内容与题目版本锁定，并生成学生待提交记录；关闭后学生不可再提交。
 */
public enum HomeworkStatus {

    DRAFT,
    PUBLISHED,
    CLOSED;

    public static boolean isValid(String value) {
        if (value == null) {
            return false;
        }
        for (HomeworkStatus status : values()) {
            if (status.name().equals(value.trim())) {
                return true;
            }
        }
        return false;
    }
}
