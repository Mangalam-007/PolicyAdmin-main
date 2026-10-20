package com.profilenexus.policy.importing;

import com.profilenexus.policy.dto.PolicyRequest;

import java.util.List;
import java.util.Map;

/** The result of validating a CSV, before any policies are saved. */
public record PolicyCsvValidationResult(List<Row> rows) {

    public PolicyCsvValidationResult {
        rows = List.copyOf(rows);
    }

    public boolean canImport() {
        return !rows.isEmpty() && rows.stream().allMatch(Row::valid);
    }

    public long validCount() {
        return rows.stream().filter(Row::valid).count();
    }

    public long invalidCount() {
        return rows.size() - validCount();
    }

    /** Record numbers include the header as record 1; quoted newlines stay in one record. */
    public record Row(int rowNumber, Map<String, String> values,
                      PolicyRequest policy, List<FieldError> errors) {
        public Row {
            values = Map.copyOf(values);
            errors = List.copyOf(errors);
        }

        public boolean valid() {
            return errors.isEmpty();
        }
    }

    public record FieldError(String field, String message) {}
}
