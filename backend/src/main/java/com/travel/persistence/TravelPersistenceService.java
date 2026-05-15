package com.travel.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.model.AgentExecutionRecord;
import com.travel.model.ChatPlanResponse;
import com.travel.model.ConversationMemory;
import com.travel.model.PlanningProgressEvent;
import com.travel.model.PlanningTask;
import com.travel.model.TravelPlanState;
import com.travel.persistence.entity.AgentExecutionRecordEntity;
import com.travel.persistence.entity.ConversationMemoryEntity;
import com.travel.persistence.entity.FinalPlanEntity;
import com.travel.persistence.entity.PlanningTaskEntity;
import com.travel.persistence.mapper.AgentExecutionRecordMapper;
import com.travel.persistence.mapper.ConversationMemoryMapper;
import com.travel.persistence.mapper.FinalPlanMapper;
import com.travel.persistence.mapper.PlanningTaskMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

@Service
public class TravelPersistenceService {

    private static final Logger log = LoggerFactory.getLogger(TravelPersistenceService.class);
    private static final Duration REDIS_TTL = Duration.ofHours(24);

    private final ObjectMapper objectMapper;
    private final ObjectProvider<PlanningTaskMapper> planningTaskMapper;
    private final ObjectProvider<ConversationMemoryMapper> conversationMemoryMapper;
    private final ObjectProvider<AgentExecutionRecordMapper> agentExecutionRecordMapper;
    private final ObjectProvider<FinalPlanMapper> finalPlanMapper;
    private final ObjectProvider<StringRedisTemplate> redisTemplate;
    private final boolean mysqlEnabled;
    private final boolean redisEnabled;

    public TravelPersistenceService(ObjectMapper objectMapper,
                                    ObjectProvider<PlanningTaskMapper> planningTaskMapper,
                                    ObjectProvider<ConversationMemoryMapper> conversationMemoryMapper,
                                    ObjectProvider<AgentExecutionRecordMapper> agentExecutionRecordMapper,
                                    ObjectProvider<FinalPlanMapper> finalPlanMapper,
                                    ObjectProvider<StringRedisTemplate> redisTemplate,
                                    @Value("${travel.persistence.mysql.enabled:true}") boolean mysqlEnabled,
                                    @Value("${travel.persistence.redis.enabled:true}") boolean redisEnabled) {
        this.objectMapper = objectMapper;
        this.planningTaskMapper = planningTaskMapper;
        this.conversationMemoryMapper = conversationMemoryMapper;
        this.agentExecutionRecordMapper = agentExecutionRecordMapper;
        this.finalPlanMapper = finalPlanMapper;
        this.redisTemplate = redisTemplate;
        this.mysqlEnabled = mysqlEnabled;
        this.redisEnabled = redisEnabled;
    }

    public void saveTaskToRedis(PlanningTask task) {
        if (!redisEnabled || task == null) {
            return;
        }
        writeRedis("travel:task:" + task.getTaskId(), toJsonQuietly(task));
    }

    public void saveTaskToMysql(PlanningTask task) {
        if (!mysqlEnabled || task == null) {
            return;
        }
        PlanningTaskMapper mapper = planningTaskMapper.getIfAvailable();
        if (mapper == null) {
            return;
        }
        try {
            PlanningTaskEntity entity = new PlanningTaskEntity();
            entity.setTaskId(task.getTaskId());
            entity.setTaskType(task.getTaskType());
            entity.setStatus(task.getStatus() != null ? task.getStatus().name() : null);
            entity.setRequestSummary(task.getRequestSummary());
            entity.setErrorMessage(task.getErrorMessage());
            entity.setSubmittedAt(task.getSubmittedAt());
            entity.setStartedAt(task.getStartedAt());
            entity.setCompletedAt(task.getCompletedAt());
            entity.setLatencyMs(task.getLatencyMs());
            entity.setResultJson(task.getResult() == null ? null : objectMapper.writeValueAsString(task.getResult()));
            upsertTask(mapper, entity);
        } catch (Exception e) {
            log.warn("Failed to persist task to MySQL, taskId={}", task.getTaskId(), e);
        }
    }

    public void saveConversationMemory(ConversationMemory memory) {
        if (memory == null) {
            return;
        }
        if (redisEnabled) {
            writeRedis("travel:memory:" + memory.getSessionId(), toJsonQuietly(memory));
        }
        if (!mysqlEnabled) {
            return;
        }
        ConversationMemoryMapper mapper = conversationMemoryMapper.getIfAvailable();
        if (mapper == null) {
            return;
        }
        try {
            ConversationMemoryEntity entity = new ConversationMemoryEntity();
            entity.setSessionId(memory.getSessionId());
            entity.setCreatedAt(memory.getCreatedAt());
            entity.setUpdatedAt(memory.getUpdatedAt());
            entity.setMemoryJson(objectMapper.writeValueAsString(memory));
            upsertMemory(mapper, entity);
        } catch (Exception e) {
            log.warn("Failed to persist memory to MySQL, sessionId={}", memory.getSessionId(), e);
        }
    }

    public void saveProgressEvent(PlanningProgressEvent event) {
        if (!redisEnabled || event == null) {
            return;
        }
        String key = "travel:events:" + event.getTaskId();
        String value = toJsonQuietly(event);
        StringRedisTemplate template = redisTemplate.getIfAvailable();
        if (template == null || value == null) {
            return;
        }
        try {
            template.opsForList().rightPush(key, value);
            template.expire(key, REDIS_TTL);
        } catch (Exception e) {
            log.warn("Failed to persist progress event to Redis, taskId={}", event.getTaskId(), e);
        }
    }

    public void saveFinalPlanAndAgentRecords(String taskId, Object result) {
        if (!mysqlEnabled || taskId == null || result == null) {
            return;
        }
        TravelPlanState plan = extractPlan(result);
        if (plan == null) {
            return;
        }
        saveFinalPlan(taskId, result, plan);
        saveAgentRecords(taskId, plan.getAgentExecutions());
    }

    private void saveFinalPlan(String taskId, Object result, TravelPlanState plan) {
        FinalPlanMapper mapper = finalPlanMapper.getIfAvailable();
        if (mapper == null) {
            return;
        }
        try {
            FinalPlanEntity entity = new FinalPlanEntity();
            entity.setTaskId(taskId);
            entity.setSessionId(result instanceof ChatPlanResponse response ? response.getSessionId() : null);
            entity.setPlanningState(plan.getPlanningState() != null ? plan.getPlanningState().name() : null);
            entity.setCreatedAt(OffsetDateTime.now());
            entity.setPlanJson(objectMapper.writeValueAsString(plan));
            upsertFinalPlan(mapper, entity);
        } catch (Exception e) {
            log.warn("Failed to persist final plan to MySQL, taskId={}", taskId, e);
        }
    }

    private void saveAgentRecords(String taskId, List<AgentExecutionRecord> records) {
        AgentExecutionRecordMapper mapper = agentExecutionRecordMapper.getIfAvailable();
        if (mapper == null || records == null || records.isEmpty()) {
            return;
        }
        try {
            for (AgentExecutionRecord record : records) {
                AgentExecutionRecordEntity entity = toEntity(taskId, record);
                if (mapper.selectById(entity.getExecutionId()) == null) {
                    mapper.insert(entity);
                } else {
                    mapper.updateById(entity);
                }
            }
        } catch (Exception e) {
            log.warn("Failed to persist agent records to MySQL, taskId={}", taskId, e);
        }
    }

    private AgentExecutionRecordEntity toEntity(String taskId, AgentExecutionRecord record) {
        AgentExecutionRecordEntity entity = new AgentExecutionRecordEntity();
        entity.setExecutionId(record.getExecutionId());
        entity.setTaskId(taskId);
        entity.setAgentName(record.getAgentName());
        entity.setStatus(record.getStatus());
        entity.setPlanningStateBefore(record.getPlanningStateBefore() != null ? record.getPlanningStateBefore().name() : null);
        entity.setPlanningStateAfter(record.getPlanningStateAfter() != null ? record.getPlanningStateAfter().name() : null);
        entity.setInputSummary(record.getInputSummary());
        entity.setOutputSummary(record.getOutputSummary());
        entity.setErrorMessage(record.getErrorMessage());
        entity.setStartedAt(record.getStartedAt());
        entity.setEndedAt(record.getEndedAt());
        entity.setLatencyMs(record.getLatencyMs());
        entity.setRecordJson(toJsonQuietly(record));
        return entity;
    }

    private TravelPlanState extractPlan(Object result) {
        if (result instanceof TravelPlanState state) {
            return state;
        }
        if (result instanceof ChatPlanResponse response) {
            return response.getPlan();
        }
        return null;
    }

    private void writeRedis(String key, String value) {
        StringRedisTemplate template = redisTemplate.getIfAvailable();
        if (template == null || value == null) {
            return;
        }
        try {
            template.opsForValue().set(key, value, REDIS_TTL);
        } catch (Exception e) {
            log.warn("Failed to write Redis key={}", key, e);
        }
    }

    private void upsertTask(PlanningTaskMapper mapper, PlanningTaskEntity entity) {
        if (mapper.selectById(entity.getTaskId()) == null) {
            mapper.insert(entity);
        } else {
            mapper.updateById(entity);
        }
    }

    private void upsertMemory(ConversationMemoryMapper mapper, ConversationMemoryEntity entity) {
        if (mapper.selectById(entity.getSessionId()) == null) {
            mapper.insert(entity);
        } else {
            mapper.updateById(entity);
        }
    }

    private void upsertFinalPlan(FinalPlanMapper mapper, FinalPlanEntity entity) {
        if (mapper.selectById(entity.getTaskId()) == null) {
            mapper.insert(entity);
        } else {
            mapper.updateById(entity);
        }
    }

    private String toJsonQuietly(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            log.warn("Failed to serialize persistence value", e);
            return null;
        }
    }
}
