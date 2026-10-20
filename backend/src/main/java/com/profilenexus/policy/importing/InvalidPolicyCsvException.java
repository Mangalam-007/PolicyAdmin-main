package com.profilenexus.policy.importing;

/** Raised when a CSV file cannot be processed into policy rows. */
public class InvalidPolicyCsvException extends RuntimeException {

    public InvalidPolicyCsvException(String message) {
        super(message);
    }
}
