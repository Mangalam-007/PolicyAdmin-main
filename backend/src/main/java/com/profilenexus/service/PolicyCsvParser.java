package com.profilenexus.service;

import com.profilenexus.exception.InvalidPolicyCsvException;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

/** Reads CSV structure only; all field values remain strings. */
@Component
public class PolicyCsvParser {

    public static final int MAX_BYTES = 1024 * 1024;
    public static final int MAX_ROWS = 1000;
    public static final List<String> HEADERS = List.of(
            "policyNumber", "customerName", "email", "policyType",
            "coverageAmount", "premium", "status", "effectiveDate", "renewalDate");

    public List<Map<String, String>> parse(byte[] file) {
        if (file == null || file.length == 0) {
            throw new InvalidPolicyCsvException("CSV file is empty");
        }
        if (file.length > MAX_BYTES) {
            throw new InvalidPolicyCsvException("CSV file exceeds 1 MiB");
        }

        String text = decode(file);
        // Some spreadsheet applications add a UTF-8 byte order mark before the header.
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }

        CSVFormat format = CSVFormat.RFC4180.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .build();

        List<Map<String, String>> rows = new ArrayList<>();
        try (CSVParser parser = format.parse(new StringReader(text))) {
            List<String> headers = parser.getHeaderNames();
            if (headers.size() != HEADERS.size()
                    || !new HashSet<>(headers).equals(new HashSet<>(HEADERS))) {
                throw new InvalidPolicyCsvException(
                        "Headers must contain each of: " + String.join(",", HEADERS));
            }

            for (CSVRecord record : parser) {
                if (rows.size() == MAX_ROWS) {
                    throw new InvalidPolicyCsvException("CSV exceeds 1000 data rows");
                }
                if (record.size() != HEADERS.size()) {
                    throw new InvalidPolicyCsvException(
                            "Record " + (record.getRecordNumber() + 1) + " has an incorrect number of columns");
                }

                Map<String, String> values = new LinkedHashMap<>();
                for (String header : HEADERS) {
                    values.put(header, record.get(header));
                }
                rows.add(Map.copyOf(values));
            }
        } catch (IOException | UncheckedIOException | IllegalArgumentException e) {
            throw new InvalidPolicyCsvException("Malformed CSV: check headers, quoting, and record structure");
        }

        if (rows.isEmpty()) {
            throw new InvalidPolicyCsvException("CSV must contain at least one data row");
        }
        return List.copyOf(rows);
    }

    private String decode(byte[] file) {
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file)).toString();
        } catch (CharacterCodingException e) {
            throw new InvalidPolicyCsvException("CSV must use UTF-8 encoding");
        }
    }
}
