package com.profilenexus.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.profilenexus.entity.PolicyAuditEvent;
import java.time.Instant;

public record PolicyHistoryResponse(
        Long id,
        PolicyAuditEvent event,
        String actor,
        Instant occurredAt,
        JsonNode before,
        JsonNode after
) {}
