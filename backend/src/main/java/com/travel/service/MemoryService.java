package com.travel.service;

import com.travel.model.ConversationMemory;
import com.travel.model.ConversationRole;
import com.travel.model.ConversationTurn;
import com.travel.model.TravelPlanState;
import com.travel.model.UserPreferences;
import com.travel.persistence.TravelPersistenceService;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class MemoryService {

    private final Map<String, ConversationMemory> memories = new ConcurrentHashMap<>();
    private final TravelPersistenceService travelPersistenceService;

    public MemoryService(TravelPersistenceService travelPersistenceService) {
        this.travelPersistenceService = travelPersistenceService;
    }

    public String normalizeSessionId(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return UUID.randomUUID().toString();
        }
        return sessionId.trim();
    }

    public ConversationMemory getOrCreate(String sessionId) {
        String normalized = normalizeSessionId(sessionId);
        return memories.computeIfAbsent(normalized, this::newMemory);
    }

    public Optional<ConversationMemory> find(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(memories.get(sessionId.trim()));
    }

    public List<ConversationMemory> listRecent() {
        return memories.values().stream()
                .sorted(Comparator.comparing(ConversationMemory::getUpdatedAt).reversed())
                .limit(20)
                .toList();
    }

    public UserPreferences currentPreferences(String sessionId) {
        return copyPreferences(getOrCreate(sessionId).getPreferences());
    }

    public void savePreferences(String sessionId, UserPreferences preferences) {
        ConversationMemory memory = getOrCreate(sessionId);
        memory.setPreferences(copyPreferences(preferences));
        touch(memory);
        travelPersistenceService.saveConversationMemory(memory);
    }

    public void savePlan(String sessionId, TravelPlanState plan) {
        ConversationMemory memory = getOrCreate(sessionId);
        memory.setLastPlan(plan);
        if (plan != null && plan.getPreferences() != null) {
            memory.setPreferences(copyPreferences(plan.getPreferences()));
        }
        touch(memory);
        travelPersistenceService.saveConversationMemory(memory);
    }

    public void appendTurn(String sessionId, ConversationRole role, String content) {
        if (content == null || content.isBlank()) {
            return;
        }
        ConversationMemory memory = getOrCreate(sessionId);
        memory.getTurns().add(ConversationTurn.builder()
                .turnId(UUID.randomUUID().toString())
                .role(role)
                .content(content)
                .createdAt(OffsetDateTime.now())
                .build());
        touch(memory);
        travelPersistenceService.saveConversationMemory(memory);
    }

    public boolean delete(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        return memories.remove(sessionId.trim()) != null;
    }

    private ConversationMemory newMemory(String sessionId) {
        OffsetDateTime now = OffsetDateTime.now();
        return ConversationMemory.builder()
                .sessionId(sessionId)
                .createdAt(now)
                .updatedAt(now)
                .preferences(UserPreferences.builder().build())
                .turns(new ArrayList<>())
                .build();
    }

    private void touch(ConversationMemory memory) {
        memory.setUpdatedAt(OffsetDateTime.now());
    }

    private UserPreferences copyPreferences(UserPreferences source) {
        if (source == null) {
            return UserPreferences.builder().build();
        }
        return UserPreferences.builder()
                .budget(source.getBudget())
                .style(source.getStyle())
                .startDate(source.getStartDate())
                .endDate(source.getEndDate())
                .departureCity(source.getDepartureCity())
                .travelers(source.getTravelers())
                .interests(source.getInterests() == null ? new ArrayList<>() : new ArrayList<>(source.getInterests()))
                .build();
    }
}
