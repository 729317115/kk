package com.travel.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@TableName("conversation_memory")
public class ConversationMemoryEntity {

    @TableId
    private String sessionId;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private String memoryJson;
}
