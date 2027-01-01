package com.aitutor.web.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 题库集成测试公共辅助方法。
 */
abstract class AbstractQuestionIntegrationTest extends AbstractLearningIntegrationTest {

    protected Map<String, Object> questionPayload(long subjectId, String code, String type,
                                                  List<Long> knowledgePointIds, String stem) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("subjectId", subjectId);
        payload.put("questionCode", code);
        payload.put("questionType", type);
        payload.put("stem", stem);
        payload.put("difficulty", 2);
        payload.put("gradeMin", 7);
        payload.put("gradeMax", 8);
        payload.put("knowledgePointIds", new ArrayList<>(knowledgePointIds));
        payload.put("options", new ArrayList<>());
        payload.put("answer", new LinkedHashMap<>());
        return payload;
    }

    protected Map<String, Object> option(String key, String content, int sortOrder) {
        Map<String, Object> option = new LinkedHashMap<>();
        option.put("optionKey", key);
        option.put("optionContent", content);
        option.put("sortOrder", sortOrder);
        return option;
    }

    protected List<Map<String, Object>> choiceOptions() {
        return new ArrayList<>(List.of(
                option("A", "√2", 40),
                option("B", "π", 30),
                option("C", "1/2", 20),
                option("D", "√3", 10)));
    }

    protected Map<String, Object> answer(Map<String, Object> answerData, String referenceAnswer,
                                         String explanation, String scoringRubric) {
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("answerData", answerData);
        answer.put("referenceAnswer", referenceAnswer);
        answer.put("explanation", explanation);
        answer.put("scoringRubric", scoringRubric);
        return answer;
    }

    protected Map<String, Object> singleChoicePayload(long subjectId, String code, List<Long> pointIds,
                                                      String stem) {
        Map<String, Object> payload = questionPayload(subjectId, code, "SINGLE_CHOICE", pointIds, stem);
        payload.put("options", choiceOptions());
        payload.put("answer", answer(
                new LinkedHashMap<>(Map.of("correctOptionKeys", List.of("C"))),
                null,
                "1/2 可以写成分数形式，是有理数。",
                null));
        return payload;
    }

    protected Map<String, Object> multipleChoicePayload(long subjectId, String code, List<Long> pointIds,
                                                        String stem) {
        Map<String, Object> payload = questionPayload(subjectId, code, "MULTIPLE_CHOICE", pointIds, stem);
        payload.put("options", new ArrayList<>(List.of(
                option("A", "2", 10),
                option("B", "3", 20),
                option("C", "4", 30),
                option("D", "5", 40))));
        payload.put("answer", answer(
                new LinkedHashMap<>(Map.of("correctOptionKeys", List.of("A", "C"))),
                null,
                "2 和 4 是偶数。",
                null));
        return payload;
    }

    protected Map<String, Object> trueFalsePayload(long subjectId, String code, List<Long> pointIds,
                                                   String stem) {
        Map<String, Object> payload = questionPayload(subjectId, code, "TRUE_FALSE", pointIds, stem);
        payload.put("answer", answer(
                new LinkedHashMap<>(Map.of("value", true)),
                null,
                "正确。",
                null));
        return payload;
    }

    protected Map<String, Object> fillBlankPayload(long subjectId, String code, List<Long> pointIds,
                                                   String stem) {
        Map<String, Object> payload = questionPayload(subjectId, code, "FILL_BLANK", pointIds, stem);
        payload.put("answer", answer(
                new LinkedHashMap<>(Map.of("blanks", List.of(List.of("4", "四"), List.of("-2")))),
                null,
                "根据方程求解。",
                null));
        return payload;
    }

    protected Map<String, Object> shortAnswerPayload(long subjectId, String code, List<Long> pointIds,
                                                     String stem) {
        Map<String, Object> payload = questionPayload(subjectId, code, "SHORT_ANSWER", pointIds, stem);
        payload.put("answer", answer(
                new LinkedHashMap<>(Map.of(
                        "scoringPoints", List.of("移项正确得 2 分", "求解正确得 2 分"))),
                "x = 2",
                "移项后求解。",
                "步骤完整、结果正确得满分"));
        return payload;
    }

    protected MvcResult performCreateQuestion(String token, Object payload) throws Exception {
        return mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andReturn();
    }

    protected long createQuestion(String token, Map<String, Object> payload) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        return readData(result).path("id").asLong();
    }

    protected JsonNode readDataOf(MvcResult result) throws Exception {
        return readData(result);
    }
}
