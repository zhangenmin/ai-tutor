package com.aitutor.learning.mapper;

import com.aitutor.learning.entity.WrongQuestion;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface WrongQuestionMapper extends BaseMapper<WrongQuestion> {
    // The function writes rows and explicitly scopes all its joins and predicates by tenant.
    @InterceptorIgnore(tenantLine = "true")
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    @Select(value = "SELECT archive_wrong_questions(#{tenantId}, #{submissionId})", affectData = true)
    int archive(@Param("tenantId") Long tenantId, @Param("submissionId") Long submissionId);
}
