package com.profilenexus.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.profilenexus.dto.PolicyCsvValidationResult;
import com.profilenexus.entity.PolicyImportSession;
import com.profilenexus.exception.ResourceNotFoundException;
import com.profilenexus.repository.PolicyImportRepository;
import jakarta.validation.Validator;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PolicyImportService {

    private final PolicyCsvValidator validator;
    private final PolicyImportRepository repository;
    private final ObjectMapper objectMapper;
    private final PolicyService policyService;
    private final Validator beanValidator;

    public PolicyImportService(PolicyCsvValidator validator, PolicyImportRepository repository,
                               ObjectMapper objectMapper, PolicyService policyService, Validator beanValidator) {
        this.validator = validator;
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.policyService = policyService;
        this.beanValidator = beanValidator;
    }

    public record Summary(int total, long valid, long invalid) {}

    public record PreviewResponse(UUID importId, PolicyImportSession.Status status,
                                  Instant expiresAt, boolean canImport, Summary summary,
                                  List<PolicyCsvValidationResult.Row> rows) {}

    public record CommitResponse(UUID importId, PolicyImportSession.Status status,
                                 int imported, int failed, Instant committedAt) {}

    public static class CommitRejectedException extends RuntimeException {
        public CommitRejectedException(String message) {
            super(message);
        }
    }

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

    @Transactional
    public CommitResponse commit(UUID importId) {
        PolicyImportSession session = repository.findByIdForUpdate(importId)
                .orElseThrow(() -> new ResourceNotFoundException("No import found with id " + importId));

        // Successful retries return the original result, even after the preview deadline.
        if (session.getStatus() == PolicyImportSession.Status.COMMITTED) {
            return committedResponse(session);
        }
        if (session.isExpired(Instant.now())) {
            throw new CommitRejectedException("Import preview has expired; upload the CSV again");
        }
        if (session.getStatus() != PolicyImportSession.Status.READY) {
            throw new CommitRejectedException("Import contains invalid rows; no policies were saved");
        }

        PolicyCsvValidationResult result;
        try {
            result = objectMapper.readValue(session.getPreviewJson(), PolicyCsvValidationResult.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to read stored import preview", e);
        }
        if (!result.canImport()) {
            throw new CommitRejectedException("Import contains invalid rows; no policies were saved");
        }

        List<String> errors = new ArrayList<>();
        Set<String> numbers = new HashSet<>();
        for (PolicyCsvValidationResult.Row row : result.rows()) {
            if (row.policy() == null) {
                throw new IllegalStateException("Stored preview is missing policy data");
            }
            beanValidator.validate(row.policy()).forEach(violation -> errors.add(
                    "Row " + row.rowNumber() + ": " + violation.getPropertyPath() + " " + violation.getMessage()));
            String number = row.policy().getPolicyNumber();
            if (number != null && !numbers.add(number.toUpperCase(Locale.ROOT))) {
                errors.add("Row " + row.rowNumber() + ": duplicate policy number in import");
            }
        }
        if (!errors.isEmpty()) {
            throw new CommitRejectedException(String.join("; ", errors));
        }

        for (PolicyCsvValidationResult.Row row : result.rows()) {
            // Existing create logic checks current duplicates. Database uniqueness handles races.
            policyService.create(row.policy());
        }
        session.markCommitted(result.rows().size(), Instant.now());
        // Flush both policy writes and the managed session update before returning.
        repository.flush();
        return committedResponse(session);
    }

    private CommitResponse committedResponse(PolicyImportSession session) {
        return new CommitResponse(session.getId(), session.getStatus(), session.getImportedCount(),
                0, session.getCommittedAt());
    }
}
