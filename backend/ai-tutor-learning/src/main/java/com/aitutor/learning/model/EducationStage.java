package com.aitutor.learning.model;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * K12 学段及其合法年级范围。
 */
public enum EducationStage {

    PRIMARY("PRIMARY", "小学", 1, 6),
    JUNIOR("JUNIOR", "初中", 7, 9),
    SENIOR("SENIOR", "高中", 10, 12);

    private final String code;
    private final String label;
    private final int minGrade;
    private final int maxGrade;

    EducationStage(String code, String label, int minGrade, int maxGrade) {
        this.code = code;
        this.label = label;
        this.minGrade = minGrade;
        this.maxGrade = maxGrade;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public int getMinGrade() {
        return minGrade;
    }

    public int getMaxGrade() {
        return maxGrade;
    }

    public static Optional<EducationStage> fromCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(stage -> stage.code.equals(normalized))
                .findFirst();
    }
}
