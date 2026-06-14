package com.securebank.transaction.service;

public final class TransferExceptions {

    private TransferExceptions() {
    }

    public static class RecipientNotFoundException extends RuntimeException {
        public RecipientNotFoundException(String email) {
            super("No user found for recipient email " + email);
        }
    }

    public static class SelfTransferException extends RuntimeException {
        public SelfTransferException() {
            super("You cannot transfer funds to yourself");
        }
    }

    public static class TransferNotFoundException extends RuntimeException {
        public TransferNotFoundException(String id) {
            super("Transfer not found: " + id);
        }
    }
}
