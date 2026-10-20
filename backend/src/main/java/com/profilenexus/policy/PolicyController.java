package com.profilenexus.policy;

import com.profilenexus.policy.dto.PolicyRequest;
import com.profilenexus.policy.dto.PolicyResponse;
import com.profilenexus.policy.importing.PolicyImportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/**
 * Baseline CRUD for insurance policies. This is the vertical slice candidates extend
 * for each assignment - search/sort/filter, CSV import, auth + RBAC,
 * soft delete + restore, audit history, and health + structured logging
 * all build on top of this controller without breaking it.
 */
@RestController
@RequestMapping("/api/policies")
public class PolicyController {

    private final PolicyService policyService;
    private final PolicyImportService policyImportService;

    public PolicyController(PolicyService policyService, PolicyImportService policyImportService) {
        this.policyService = policyService;
        this.policyImportService = policyImportService;
    }

    @PostMapping(value = "/import/preview", consumes = "multipart/form-data")
    public PolicyImportService.PreviewResponse previewImport(@RequestPart("file") MultipartFile file)
            throws IOException {
        return policyImportService.preview(file.getBytes());
    }

    @GetMapping
    public List<PolicyResponse> list(
            @RequestParam(name = "name", required = false) String name,
            @RequestParam(name = "email", required = false) String email,
            @RequestParam(name = "policyNumber", required = false) String policyNumber,
            @RequestParam(name = "sort", required = false) String sort) {
        return policyService.list(name, email, policyNumber, sort);
    }

    @GetMapping("/{id}")
    public PolicyResponse get(@PathVariable Long id) {
        return policyService.get(id);
    }

    @PostMapping
    public ResponseEntity<PolicyResponse> create(@Valid @RequestBody PolicyRequest request) {
        PolicyResponse created = policyService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    public PolicyResponse update(@PathVariable Long id, @Valid @RequestBody PolicyRequest request) {
        return policyService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        policyService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
