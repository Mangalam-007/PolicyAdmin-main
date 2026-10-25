package com.profilenexus.service;

import com.profilenexus.dto.PolicyCsvValidationResult;
import com.profilenexus.entity.Policy;
import com.profilenexus.exception.InvalidPolicyCsvException;
import com.profilenexus.repository.PolicyRepository;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class PolicyCsvValidatorTest {
    private static ValidatorFactory factory;
    private final Set<String> existingNumbers = new HashSet<>();
    private final List<String> lookups = new ArrayList<>();
    private PolicyCsvValidator validator;

    private static final String HEADER = String.join(",", PolicyCsvParser.HEADERS) + "\n";
    private static final String VALID_ROW =
            "POL-001,\"Smith, Jane\",jane@example.com,AUTO,10000,100,ACTIVE,2026-01-01,2027-01-01\n";

    @BeforeAll
    static void createValidatorFactory() {
        factory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void closeValidatorFactory() {
        factory.close();
    }

    @BeforeEach
    void setUp() {
        // A read-only repository test double: any unexpected call, including save, fails.
        PolicyRepository repository = (PolicyRepository) Proxy.newProxyInstance(
                PolicyRepository.class.getClassLoader(), new Class<?>[]{PolicyRepository.class},
                (proxy, method, args) -> {
                    if (!method.getName().equals("existsByPolicyNumberIgnoreCase")) {
                        throw new AssertionError("Unexpected repository call: " + method.getName());
                    }
                    String number = (String) args[0];
                    lookups.add(number);
                    return existingNumbers.contains(number.toLowerCase(Locale.ROOT));
                });
        validator = new PolicyCsvValidator(new PolicyCsvParser(), factory.getValidator(), repository);
    }

    private PolicyCsvValidationResult validate(String csv) {
        return validator.validate(csv.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void convertsValidRowsAndOnlyReadsRepository() {
        var result = validate("\uFEFF" + HEADER + VALID_ROW.replace("POL-001", " POL-001 "));
        assertThat(result.canImport()).isTrue();
        assertThat(result.validCount()).isEqualTo(1);
        assertThat(result.invalidCount()).isZero();
        var row = result.rows().getFirst();
        assertThat(row.rowNumber()).isEqualTo(2);
        assertThat(row.policy().getCustomerName()).isEqualTo("Smith, Jane");
        assertThat(row.policy().getPolicyNumber()).isEqualTo("POL-001");
        assertThat(row.values().get("policyNumber")).isEqualTo(" POL-001 ");
        assertThat(row.policy().getPremium()).isEqualByComparingTo("100");
        assertThat(row.policy().getEffectiveDate()).hasToString("2026-01-01");
        assertThat(lookups).containsExactly("POL-001");
    }

    @Test
    void collectsConversionAndValidationErrorsWithoutLosingValidRows() {
        String bad = VALID_ROW.replace("POL-001", "POL-002").replace("jane@example.com", "bad")
                .replace("AUTO", "BOAT").replace("10000", "abc").replace("2026-01-01", "2026-02-30");
        var result = validate(HEADER + VALID_ROW + bad);
        assertThat(result.canImport()).isFalse();
        assertThat(result.validCount()).isEqualTo(1);
        assertThat(result.invalidCount()).isEqualTo(1);
        assertThat(result.rows().get(1).errors()).extracting(PolicyCsvValidationResult.FieldError::field)
                .containsExactlyInAnyOrder("email", "policyType", "coverageAmount", "effectiveDate");
        assertThat(result.rows().get(1).values().get("coverageAmount")).isEqualTo("abc");
    }

    @Test
    void requiredFieldsUseExistingPolicyRequestConstraints() {
        var result = validate(HEADER + ",,,,,,,,\n");
        assertThat(result.rows().getFirst().errors()).hasSize(9);
        assertThat(result.canImport()).isFalse();
        assertThat(lookups).isEmpty();
    }

    @Test
    void flagsEveryOccurrenceOfDuplicateIgnoringCaseAndWhitespace() {
        var result = validate(HEADER + VALID_ROW + VALID_ROW.replace("POL-001", " pol-001 "));
        assertThat(result.invalidCount()).isEqualTo(2);
        assertThat(result.rows()).allSatisfy(row -> assertThat(row.errors())
                .contains(new PolicyCsvValidationResult.FieldError("policyNumber", "Duplicate policy number in CSV")));
    }

    @Test
    void flagsPolicyAlreadyInDatabase() {
        existingNumbers.add("pol-001");
        assertThat(validate(HEADER + VALID_ROW).rows().getFirst().errors())
                .contains(new PolicyCsvValidationResult.FieldError("policyNumber", "Policy number already exists"));
    }

    @Test
    void quotedNewlinesAndEscapedQuotesDoNotChangeRecordNumbering() {
        var result = validate(HEADER + VALID_ROW.replace("Smith, Jane", "Smith, \"\"Jane\"\"\nJr")
                + VALID_ROW.replace("POL-001", "POL-002"));
        assertThat(result.rows().getFirst().policy().getCustomerName()).isEqualTo("Smith, \"Jane\"\nJr");
        assertThat(result.rows()).extracting(PolicyCsvValidationResult.Row::rowNumber).containsExactly(2, 3);
    }

    @Test
    void rejectsEmptyMalformedAndIncorrectlyStructuredFilesBeforeDatabaseAccess() {
        for (String csv : List.of("", "   ", HEADER, "wrong,headers\nA,B", HEADER + "A,B\n",
                HEADER.replace("customerName", "policyNumber") + VALID_ROW,
                HEADER.replace("customerName", "unknown") + VALID_ROW,
                HEADER + "\"unterminated")) {
            assertThatThrownBy(() -> validate(csv)).isInstanceOf(InvalidPolicyCsvException.class);
        }
        assertThat(lookups).isEmpty();
    }

    @Test
    void rejectsInvalidEncodingAndFilesOverLimits() {
        assertThatThrownBy(() -> validator.validate(new byte[]{(byte) 0xC3, 0x28}))
                .isInstanceOf(InvalidPolicyCsvException.class).hasMessageContaining("UTF-8");
        assertThatThrownBy(() -> validator.validate(new byte[PolicyCsvParser.MAX_BYTES + 1]))
                .isInstanceOf(InvalidPolicyCsvException.class).hasMessageContaining("1 MiB");
        assertThatThrownBy(() -> validate(HEADER + VALID_ROW.repeat(PolicyCsvParser.MAX_ROWS + 1)))
                .isInstanceOf(InvalidPolicyCsvException.class).hasMessageContaining("1000");
        assertThat(lookups).isEmpty();
    }
}
