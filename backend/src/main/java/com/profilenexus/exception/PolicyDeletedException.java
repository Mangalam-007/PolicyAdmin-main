package com.profilenexus.exception;

public class PolicyDeletedException extends RuntimeException {

    public PolicyDeletedException(Long policyId) {
        super("Policy " + policyId + " is deleted. Restore the policy before updating it.");
    }
}
