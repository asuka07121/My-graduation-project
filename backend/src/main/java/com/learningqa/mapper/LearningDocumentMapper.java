package com.learningqa.mapper;

import com.learningqa.entity.LearningDocument;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface LearningDocumentMapper
        extends BaseMapper<LearningDocument> {
    @Select("SELECT code FROM study_course WHERE code=#{code} AND enabled=TRUE FOR UPDATE")
    String lockActiveCourse(@Param("code") String code);

    // 一次查出当前账号所有文档的实际覆盖率，兼容旧版只写 UPLOADED 的记录。
    // 每个片段和模型最多对应一条向量。换模型或缺少任一片段时不能显示已就绪。
    @Select("""
            SELECT d.id, d.shared, d.original_name, d.course_code, d.file_size, d.created_at,
                   COUNT(c.id) AS chunk_count, COUNT(e.chunk_id) AS embedding_count,
                   CASE
                     WHEN COUNT(c.id) > 0 AND COUNT(e.chunk_id) = COUNT(c.id)
                          AND MIN(e.dimension) > 0 AND MIN(e.dimension) = MAX(e.dimension) THEN 'READY'
                     WHEN d.status = 'FAILED' THEN 'FAILED'
                     WHEN COUNT(c.id) > 0 THEN 'PROCESSING'
                     ELSE 'UPLOADED'
                   END AS status
            FROM learning_document d
            LEFT JOIN document_chunk c ON c.document_id = d.id
            LEFT JOIN document_embedding e ON e.chunk_id = c.id AND e.model_name = #{model}
            WHERE (d.shared=TRUE OR (#{admin}=FALSE AND d.user_id = #{userId}))
            GROUP BY d.id, d.shared, d.original_name, d.course_code, d.file_size, d.created_at, d.status
            ORDER BY d.id DESC
            """)
    List<LearningDocument> listVisible(@Param("userId") long userId, @Param("admin") boolean admin, @Param("model") String model);

    @Select("SELECT user_id FROM learning_document WHERE shared=TRUE AND id=#{id}")
    java.util.Optional<Long> publicOwner(long id);

    @Update("""
            UPDATE learning_document SET status = 'FAILED'
            WHERE id = #{id} AND user_id = #{userId}
              AND NOT EXISTS (SELECT 1 FROM document_chunk WHERE document_id = #{id})
            """)
    int markFailedIfEmpty(@Param("userId") long userId, @Param("id") long id);

    default LearningDocument findOwned(long userId, long documentId) {
        return selectOne(Wrappers.<LearningDocument>lambdaQuery()
                .eq(LearningDocument::getUserId, userId)
                .eq(LearningDocument::getId, documentId));
    }
}
