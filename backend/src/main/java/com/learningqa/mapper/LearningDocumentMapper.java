package com.learningqa.mapper;

import com.learningqa.entity.LearningDocument;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface LearningDocumentMapper
        extends BaseMapper<LearningDocument> {
    default List<LearningDocument> listOwned(long userId) {
        return selectList(Wrappers.<LearningDocument>lambdaQuery()
                .eq(LearningDocument::getUserId, userId)
                .orderByDesc(LearningDocument::getId));
    }

    default LearningDocument findOwned(long userId, long documentId) {
        return selectOne(Wrappers.<LearningDocument>lambdaQuery()
                .eq(LearningDocument::getUserId, userId)
                .eq(LearningDocument::getId, documentId));
    }
}
