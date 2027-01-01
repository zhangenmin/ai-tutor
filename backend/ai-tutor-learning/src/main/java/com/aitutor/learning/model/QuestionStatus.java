package com.aitutor.learning.model;

/**
 * 题目与题目版本状态。
 * <p>题目状态与版本状态共用同一组取值，但各自独立流转：
 * 题目记录逻辑身份的整体状态，版本记录具体内容版本的生命周期。
 */
public enum QuestionStatus {

    DRAFT,
    PUBLISHED,
    ARCHIVED;

    public static boolean isValid(String value) {
        if (value == null) {
            return false;
        }
        for (QuestionStatus status : values()) {
            if (status.name().equals(value)) {
                return true;
            }
        }
        return false;
    }
}
