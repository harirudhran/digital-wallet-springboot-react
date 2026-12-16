package com.payvault.wallet.exception;

public class InvalidSignatureException extends RuntimeException {
    public InvalidSignatureException() {
        super("Invalid webhook signature");
    }
}