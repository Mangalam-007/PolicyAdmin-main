package com.profilenexus.controller;

import com.profilenexus.dto.PolicyRequest;
import com.profilenexus.dto.PolicyHistoryResponse;
import com.profilenexus.dto.PolicyResponse;
import com.profilenexus.service.PolicyImportService;
import com.profilenexus.service.PolicyHistoryService;
import com.profilenexus.service.PolicyService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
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
    private final PolicyHistoryService policyHistoryService;

    public PolicyController(PolicyService policyService, PolicyImportService policyImportService,
                            PolicyHistoryService policyHistoryService) {
        this.policyService = policyService;
        this.policyImportService = policyImportService;
        this.policyHistoryService = policyHistoryService;
    }

    @PostMapping(value = "/import/preview", consumes = "multipart/form-data")
    public PolicyImportService.PreviewResponse previewImport(@RequestPart("file") MultipartFile file)
            throws IOException {
        return policyImportService.preview(file.getBytes());
    }

    public record CommitImportRequest(@NotNull(message = "import ID is required") UUID importId) {}

    @PostMapping("/import/commit")
    public PolicyImportService.CommitResponse commitImport(@Valid @RequestBody CommitImportRequest request) {
        return policyImportService.commit(request.importId());
    }

    @GetMapping
    public List<PolicyResponse> list(
            @RequestParam(name = "name", required = false) String name,
            @RequestParam(name = "email", required = false) String email,
            @RequestParam(name = "policyNumber", required = false) String policyNumber,
            @RequestParam(name = "sort", required = false) String sort) {
        return policyService.list(name, email, policyNumber, sort);
    }

    @GetMapping("/deleted")
    public List<PolicyResponse> listDeleted(
            @RequestParam(name = "name", required = false) String name,
            @RequestParam(name = "email", required = false) String email,
            @RequestParam(name = "policyNumber", required = false) String policyNumber,
            @RequestParam(name = "sort", required = false) String sort) {
        return policyService.listDeleted(name, email, policyNumber, sort);
    }

    @GetMapping("/deleted/{id}")
    public PolicyResponse getDeleted(@PathVariable Long id) {
        return policyService.getDeleted(id);
    }

    @PutMapping("/{id}/restore")
    public PolicyResponse restore(@PathVariable Long id) {
        return policyService.restore(id);
    }

    @GetMapping("/{id}/history")
    public List<PolicyHistoryResponse> history(@PathVariable Long id) {
        return policyHistoryService.history(id);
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
