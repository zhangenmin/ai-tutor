package com.aitutor.learning.dto;

import com.aitutor.learning.entity.WrongQuestionReview;

import java.time.OffsetDateTime;

public record WrongQuestionReviewVo(
        Long id,
        String note,
        String errorReason,
        String masteryStatus,
        OffsetDateTime reviewedAt
) {
    public static WrongQuestionReviewVo from(WrongQuestionReview review) {
        return new WrongQuestionReviewVo(review.getId(), review.getNote(), review.getErrorReason(),
                review.getMasteryStatus(), review.getReviewedAt());
    }
}
