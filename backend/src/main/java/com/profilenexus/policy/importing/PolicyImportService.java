package com.profilenexus.policy.importing;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class PolicyImportService {

    private final PolicyCsvValidator validator;
    private final PolicyImportRepository repository;
    private final ObjectMapper objectMapper;

    public PolicyImportService(PolicyCsvValidator validator, PolicyImportRepository repository,
                               ObjectMapper objectMapper) {
        this.validator = validator;
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public record Summary(int total, long valid, long invalid) {}

    public record PreviewResponse(UUID importId, PolicyImportSession.Status status,
                                  Instant expiresAt, boolean canImport, Summary summary,
                                  List<PolicyCsvValidationResult.Row> rows) {}

    @Transactional
    public PreviewResponse preview(byte[] file) {
        PolicyCsvValidationResult result = validator.validate(file);

        String previewJson;
        try {
            previewJson = objectMapper.writeValueAsString(result);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize import preview", e);
        }

        PolicyImportSession session = new PolicyImportSession(
                previewJson, result.canImport(), Instant.now());
        repository.save(session);

        Summary summary = new Summary(result.rows().size(), result.validCount(), result.invalidCount());
        return new PreviewResponse(session.getId(), session.getStatus(), session.getExpiresAt(),
                result.canImport(), summary, result.rows());
    }
}
