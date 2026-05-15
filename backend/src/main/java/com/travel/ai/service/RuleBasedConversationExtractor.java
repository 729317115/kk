package com.travel.ai.service;

import com.travel.ai.dto.ConversationExtraction;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.travel.model.UserPreferences;

final class RuleBasedConversationExtractor {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final Pattern BUDGET_PATTERN = Pattern.compile("预算\\s*([0-9]+(?:\\.[0-9]+)?)(万|w|W|千|k|K)?");
    private static final Pattern DEPARTURE_PATTERN = Pattern.compile("从\\s*([\\p{IsHan}A-Za-z]{2,20}?)(?:出发|飞|走)");
    private static final Pattern TRAVELERS_DIGIT_PATTERN = Pattern.compile("([0-9]+)\\s*(?:个?人|位)");
    private static final Pattern TRIP_DURATION_PATTERN = Pattern.compile("[一二两三四五六七八九十0-9]+\\s*(?:日|天)\\s*游");
    private static final Pattern ROUTE_TRIP_PATTERN = Pattern.compile("[\\p{IsHan}A-Za-z]{2,20}\\s*(?:到|去)\\s*[\\p{IsHan}A-Za-z]{2,20}");
    private static final Pattern DATE_RANGE_FULL_PATTERN = Pattern.compile(
            "((?:20\\d{2})?)年?\\s*(\\d{1,2})月\\s*(\\d{1,2})日\\s*(?:到|至|-|~)\\s*((?:20\\d{2})?)年?\\s*(\\d{1,2})月\\s*(\\d{1,2})日"
    );
    private static final Map<String, Integer> CN_NUMBERS = createChineseNumbers();

    private RuleBasedConversationExtractor() {
    }

    static ConversationExtraction extract(String message, LocalDate currentDate) {
        ConversationExtraction.ConversationExtractionBuilder builder = ConversationExtraction.builder();
        if (message == null || message.isBlank()) {
            return builder.build();
        }

        parseBudget(message).ifPresent(builder::budget);
        parseDepartureCity(message).ifPresent(builder::departureCity);
        parseTravelers(message).ifPresent(builder::travelers);

        DateRange dateRange = parseDateRange(message, currentDate);
        if (dateRange != null) {
            builder.startDate(dateRange.start().format(DATE_FORMATTER));
            builder.endDate(dateRange.end().format(DATE_FORMATTER));
        }

        inferStyle(message).ifPresent(builder::style);
        return builder.build();
    }

    static boolean isTravelPlanningIntent(String message, UserPreferences existingPreferences) {
        if (message == null || message.isBlank()) {
            return false;
        }

        String normalized = message.trim();
        if (isCasualChatIntent(normalized)) {
            return false;
        }
        if (hasExistingTravelContext(existingPreferences) && hasTravelFollowUpSignal(normalized)) {
            return true;
        }

        if (containsAny(normalized, "行程", "旅游", "旅行", "出游", "出行", "度假", "攻略", "景点", "酒店", "机票", "航班", "高铁", "自驾", "目的地")) {
            return true;
        }
        if (containsAny(normalized, "规划", "计划", "安排", "推荐", "帮我", "我想", "想去", "准备去", "打算去")
                && containsAny(normalized, "去", "到", "游", "玩", "出发", "预算", "几天", "三日", "五日")) {
            return true;
        }
        if (BUDGET_PATTERN.matcher(normalized).find()
                && containsAny(normalized, "去", "到", "游", "玩", "旅行", "旅游")) {
            return true;
        }
        if (TRIP_DURATION_PATTERN.matcher(normalized).find()) {
            return true;
        }
        return ROUTE_TRIP_PATTERN.matcher(normalized).find()
                && containsAny(normalized, "游", "玩", "旅行", "旅游", "行程", "预算");
    }

    private static boolean isCasualChatIntent(String message) {
        return containsAny(message, "几点", "现在时间", "当前时间", "几点了", "笑话", "你好")
                || message.equalsIgnoreCase("hi")
                || message.equalsIgnoreCase("hello");
    }

    private static boolean hasExistingTravelContext(UserPreferences preferences) {
        if (preferences == null) {
            return false;
        }
        return preferences.getBudget() != null
                || preferences.getStartDate() != null
                || preferences.getEndDate() != null
                || preferences.getTravelers() > 0
                || hasText(preferences.getDepartureCity())
                || preferences.getStyle() != null
                || (preferences.getInterests() != null && !preferences.getInterests().isEmpty());
    }

    private static boolean hasTravelFollowUpSignal(String message) {
        return BUDGET_PATTERN.matcher(message).find()
                || TRAVELERS_DIGIT_PATTERN.matcher(message).find()
                || DATE_RANGE_FULL_PATTERN.matcher(message).find()
                || containsAny(message, "预算", "从", "出发", "几个人", "几位", "个人", "人", "位", "日期", "时间", "天", "日", "轻松", "休闲", "探险", "文化", "豪华", "省钱");
    }
    private static java.util.Optional<BigDecimal> parseBudget(String message) {
        Matcher matcher = BUDGET_PATTERN.matcher(message);
        if (!matcher.find()) {
            return java.util.Optional.empty();
        }

        BigDecimal value = new BigDecimal(matcher.group(1));
        String unit = matcher.group(2);
        if (unit != null) {
            switch (unit) {
                case "万", "w", "W" -> value = value.multiply(BigDecimal.valueOf(10000));
                case "千", "k", "K" -> value = value.multiply(BigDecimal.valueOf(1000));
                default -> {
                }
            }
        }
        return java.util.Optional.of(value.stripTrailingZeros());
    }

    private static java.util.Optional<String> parseDepartureCity(String message) {
        Matcher matcher = DEPARTURE_PATTERN.matcher(message);
        if (matcher.find()) {
            return java.util.Optional.of(matcher.group(1).trim());
        }
        return java.util.Optional.empty();
    }

    private static java.util.Optional<Integer> parseTravelers(String message) {
        Matcher digitMatcher = TRAVELERS_DIGIT_PATTERN.matcher(message);
        if (digitMatcher.find()) {
            return java.util.Optional.of(Integer.parseInt(digitMatcher.group(1)));
        }

        for (Map.Entry<String, Integer> entry : CN_NUMBERS.entrySet()) {
            if (message.contains(entry.getKey() + "个人")
                    || message.contains(entry.getKey() + "人")
                    || message.contains(entry.getKey() + "位")) {
                return java.util.Optional.of(entry.getValue());
            }
        }
        return java.util.Optional.empty();
    }

    private static DateRange parseDateRange(String message, LocalDate currentDate) {
        Matcher matcher = DATE_RANGE_FULL_PATTERN.matcher(message);
        if (!matcher.find()) {
            return null;
        }

        int startYear = parseYearOrDefault(matcher.group(1), currentDate.getYear());
        int startMonth = Integer.parseInt(matcher.group(2));
        int startDay = Integer.parseInt(matcher.group(3));

        int endYear = parseYearOrDefault(matcher.group(4), startYear);
        int endMonth = Integer.parseInt(matcher.group(5));
        int endDay = Integer.parseInt(matcher.group(6));

        return new DateRange(
                LocalDate.of(startYear, startMonth, startDay),
                LocalDate.of(endYear, endMonth, endDay)
        );
    }

    private static int parseYearOrDefault(String value, int defaultYear) {
        if (value == null || value.isBlank()) {
            return defaultYear;
        }
        return Integer.parseInt(value);
    }

    private static java.util.Optional<String> inferStyle(String message) {
        if (containsAny(message, "轻松", "休闲", "放松", "慢节奏")) {
            return java.util.Optional.of("RELAXED");
        }
        if (containsAny(message, "探险", "冒险", "徒步", "刺激")) {
            return java.util.Optional.of("ADVENTURE");
        }
        if (containsAny(message, "人文", "历史", "文化", "博物馆")) {
            return java.util.Optional.of("CULTURE");
        }
        if (containsAny(message, "豪华", "奢华", "高端", "精品")) {
            return java.util.Optional.of("LUXURY");
        }
        if (containsAny(message, "省钱", "穷游", "性价比", "便宜")) {
            return java.util.Optional.of("BUDGET_FRIENDLY");
        }
        return java.util.Optional.empty();
    }

    private static boolean containsAny(String message, String... keywords) {
        for (String keyword : keywords) {
            if (message.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static Map<String, Integer> createChineseNumbers() {
        Map<String, Integer> values = new LinkedHashMap<>();
        values.put("十", 10);
        values.put("九", 9);
        values.put("八", 8);
        values.put("七", 7);
        values.put("六", 6);
        values.put("五", 5);
        values.put("四", 4);
        values.put("三", 3);
        values.put("两", 2);
        values.put("二", 2);
        values.put("一", 1);
        return values;
    }

    private record DateRange(LocalDate start, LocalDate end) {
    }
}


