package com.securebank.auth.service;

/**
 * Raised when a supplied current password does not match during a password change.
 */
public class InvalidPasswordException extends RuntimeException {

    public InvalidPasswordException() {
        super("Current password is incorrect");
    }
}
