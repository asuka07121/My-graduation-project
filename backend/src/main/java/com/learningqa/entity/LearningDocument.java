package com.learningqa.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("learning_document")
public class LearningDocument {

    @TableId(type = IdType.AUTO)
    private Long id;

    @JsonIgnore
    private Long userId;
    private String originalName;
    @JsonIgnore
    private String storageKey;
    private String courseCode;
    private Long fileSize;
    private String status;
    private boolean shared;
    private LocalDateTime createdAt;

    // 列表查询按当前模型统计，上传新资料时两个计数均为 0。
    @TableField(exist = false)
    private int chunkCount;
    @TableField(exist = false)
    private int embeddingCount;
}
