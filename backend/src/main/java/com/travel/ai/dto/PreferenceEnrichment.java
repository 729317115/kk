package com.travel.ai.dto;

import lombok.Data;

import java.util.List;

@Data
public class PreferenceEnrichment {

    private String style;
    private List<String> interests;
    private String note;
}
