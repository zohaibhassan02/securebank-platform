package com.securebank.auth.service;

/**
 * Raised when a referenced resource (e.g. the authenticated user) cannot be found.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
