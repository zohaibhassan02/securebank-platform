package com.securebank.wallet.service;

/**
 * Service-layer exceptions, grouped so the web layer can map each to a problem+json response.
 */
public final class WalletExceptions {

    private WalletExceptions() {
    }

    public static class WalletNotFoundException extends RuntimeException {
        public WalletNotFoundException(String userId) {
            super("No wallet found for user " + userId);
        }
    }

    public static class InsufficientFundsException extends RuntimeException {
        public InsufficientFundsException() {
            super("Insufficient funds for this withdrawal");
        }
    }

    public static class CurrencyMismatchException extends RuntimeException {
        public CurrencyMismatchException(String requested, String walletCurrency) {
            super("Requested currency " + requested + " does not match wallet currency " + walletCurrency);
        }
    }

    public static class ConcurrentUpdateException extends RuntimeException {
        public ConcurrentUpdateException() {
            super("The wallet was modified concurrently; please retry");
        }
    }
}
