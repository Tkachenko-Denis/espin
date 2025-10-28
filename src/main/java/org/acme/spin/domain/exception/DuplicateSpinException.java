package org.acme.spin.domain.exception;

public class DuplicateSpinException extends RuntimeException {
    public DuplicateSpinException(String message) {
        super(message);
    }
}
