package com.profilenexus.repository;

import com.profilenexus.entity.PolicyHistory;
import java.util.List;
import org.springframework.data.repository.Repository;

public interface PolicyHistoryRepository extends Repository<PolicyHistory, Long> {

    PolicyHistory save(PolicyHistory history);

    List<PolicyHistory> findByPolicyIdOrderByOccurredAtDescIdDesc(Long policyId);
}
