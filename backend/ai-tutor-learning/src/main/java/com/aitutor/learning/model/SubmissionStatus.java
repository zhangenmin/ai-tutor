package com.aitutor.learning.model;

/**
 * 作业提交状态机：待提交 → 待批改 → 已批改。
 */
public enum SubmissionStatus {

    PENDING_SUBMIT,
    PENDING_GRADE,
    GRADED;

    public static boolean isValid(String value) {
        if (value == null) {
            return false;
        }
        for (SubmissionStatus status : values()) {
            if (status.name().equals(value.trim())) {
                return true;
            }
        }
        return false;
    }
}
