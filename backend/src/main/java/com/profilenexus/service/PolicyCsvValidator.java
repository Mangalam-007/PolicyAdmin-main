package com.profilenexus.service;

import com.profilenexus.dto.PolicyCsvValidationResult.FieldError;
import com.profilenexus.dto.PolicyCsvValidationResult.Row;
import com.profilenexus.dto.PolicyCsvValidationResult;
import com.profilenexus.dto.PolicyRequest;
import com.profilenexus.entity.Policy;
import com.profilenexus.entity.PolicyStatus;
import com.profilenexus.entity.PolicyType;
import com.profilenexus.repository.PolicyRepository;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PolicyCsvValidator {

    private final PolicyCsvParser parser;
    private final Validator validator;
    private final PolicyRepository repository;

    public PolicyCsvValidator(PolicyCsvParser parser, Validator validator, PolicyRepository repository) {
        this.parser = parser;
        this.validator = validator;
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PolicyCsvValidationResult validate(byte[] file) {
        List<Map<String, String>> parsedRows = parser.parse(file);
        Map<String, Integer> counts = new HashMap<>();
        for (Map<String, String> values : parsedRows) {
            counts.merge(normalizedNumber(values.get("policyNumber")), 1, Integer::sum);
        }

        List<Row> rows = new ArrayList<>();
        for (int index = 0; index < parsedRows.size(); index++) {
            Map<String, String> values = parsedRows.get(index);
            List<FieldError> errors = new ArrayList<>();
            PolicyRequest policy = new PolicyRequest(
                    values.get("policyNumber").strip(),
                    values.get("customerName").strip(),
                    values.get("email").strip(),
                    convert(values, "policyType", PolicyType::valueOf, errors),
                    convert(values, "coverageAmount", BigDecimal::new, errors),
                    convert(values, "premium", BigDecimal::new, errors),
                    convert(values, "status", PolicyStatus::valueOf, errors),
                    convert(values, "effectiveDate", LocalDate::parse, errors),
                    convert(values, "renewalDate", LocalDate::parse, errors));

            // Reuse the same annotations checked by @Valid on normal policy creation.
            validator.validate(policy).stream()
                    .sorted(Comparator.comparing(violation -> violation.getPropertyPath().toString()))
                    .forEach(violation -> {
                        String field = violation.getPropertyPath().toString();
                        // A conversion error already explains why this field is null.
                        if (errors.stream().noneMatch(error -> error.field().equals(field))) {
                            errors.add(new FieldError(field, violation.getMessage()));
                        }
                    });

            String number = policy.getPolicyNumber();
            if (!number.isBlank()) {
                if (counts.get(normalizedNumber(number)) > 1) {
                    errors.add(new FieldError("policyNumber", "Duplicate policy number in CSV"));
                }
                if (repository.existsByPolicyNumberIgnoreCase(number)) {
                    errors.add(new FieldError("policyNumber", "Policy number already exists"));
                }
            }
            // Header is record 1, so the first data record is record 2.
            rows.add(new Row(index + 2, values, policy, errors));
        }
        return new PolicyCsvValidationResult(rows);
    }

    private String normalizedNumber(String number) {
        return number.strip().toLowerCase(Locale.ROOT);
    }

    private <T> T convert(Map<String, String> values, String field,
                          Function<String, T> converter, List<FieldError> errors) {
        String value = values.get(field).strip();
        if (value.isEmpty()) {
            return null; // Required-field validation supplies the error message.
        }
        try {
            return converter.apply(value);
        } catch (IllegalArgumentException | DateTimeException e) {
            errors.add(new FieldError(field, "Invalid value: " + value));
            return null;
        }
    }
}
