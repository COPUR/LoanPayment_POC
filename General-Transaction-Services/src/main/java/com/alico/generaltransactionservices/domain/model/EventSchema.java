package com.alico.generaltransactionservices.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventSchema {
    private Long id;
    private String eventType;
    private String version;
    private String schemaJson;
    private String description;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
