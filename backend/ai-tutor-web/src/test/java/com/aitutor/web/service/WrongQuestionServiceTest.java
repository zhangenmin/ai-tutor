package com.aitutor.web.service;

import com.aitutor.common.exception.BusinessException;
import com.aitutor.learning.dto.WrongQuestionMasteryRequest;
import com.aitutor.learning.dto.WrongQuestionReviewRequest;
import com.aitutor.learning.dto.WrongQuestionReviewVo;
import com.aitutor.learning.entity.WrongQuestion;
import com.aitutor.learning.entity.WrongQuestionReview;
import com.aitutor.learning.mapper.KnowledgePointMapper;
import com.aitutor.learning.mapper.QuestionOptionMapper;
import com.aitutor.learning.mapper.SubjectMapper;
import com.aitutor.learning.mapper.WrongQuestionMapper;
import com.aitutor.learning.mapper.WrongQuestionReviewMapper;
import com.aitutor.learning.service.WrongQuestionService;
import com.aitutor.student.entity.Student;
import com.aitutor.student.mapper.StudentMapper;
import com.aitutor.student.service.StudentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WrongQuestionServiceTest {

    @Test
    void replayReturnsOriginalRecordAndNeverRevertsNewerSelfAssessment() {
        WrongQuestionMapper wrongMapper = mock(WrongQuestionMapper.class);
        WrongQuestionReviewMapper reviewMapper = mock(WrongQuestionReviewMapper.class);
        StudentService studentService = mock(StudentService.class);
        WrongQuestionService service = new WrongQuestionService(wrongMapper, reviewMapper,
                mock(QuestionOptionMapper.class), new ObjectMapper(), mock(KnowledgePointMapper.class),
                mock(SubjectMapper.class), mock(StudentMapper.class), studentService);
        Student student = new Student();
        student.setId(11L);
        when(studentService.resolveCurrentStudent()).thenReturn(student);
        WrongQuestion question = new WrongQuestion();
        question.setId(21L);
        question.setStudentId(11L);
        question.setMasteryStatus("UNMASTERED");
        when(wrongMapper.selectOne(any())).thenReturn(question);
        AtomicReference<WrongQuestionReview> inserted = new AtomicReference<>();
        when(reviewMapper.insert(any(WrongQuestionReview.class))).thenAnswer(invocation -> {
            WrongQuestionReview record = invocation.getArgument(0);
            record.setId(31L);
            inserted.set(record);
            return 1;
        });
        when(reviewMapper.selectOne(any())).thenAnswer(invocation -> inserted.get());
        String key = UUID.randomUUID().toString();
        WrongQuestionReviewRequest review = new WrongQuestionReviewRequest(key, "订正", "错因", "MASTERED");
        WrongQuestionReviewVo first = service.addReview(21L, review);
        assertEquals("MASTERED", question.getMasteryStatus());
        assertEquals(0, first.reviewedAt().getNano() % 1000);
        service.updateMastery(21L, new WrongQuestionMasteryRequest("UNMASTERED"));
        assertEquals("UNMASTERED", question.getMasteryStatus());
        clearInvocations(wrongMapper, reviewMapper);

        assertEquals(first, service.addReview(21L, review));
        assertEquals("UNMASTERED", question.getMasteryStatus());
        verify(reviewMapper, never()).insert(any(WrongQuestionReview.class));
        verify(wrongMapper, never()).updateById(any(WrongQuestion.class));
        assertThrows(BusinessException.class, () -> service.addReview(21L,
                new WrongQuestionReviewRequest(key, "不同内容", "错因", "MASTERED")));
        verify(reviewMapper, never()).insert(any(WrongQuestionReview.class));
        verify(wrongMapper, never()).updateById(any(WrongQuestion.class));
    }
}
