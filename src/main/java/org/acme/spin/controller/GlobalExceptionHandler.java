package org.acme.spin.controller;

import org.acme.spin.domain.ApiError;
import org.acme.spin.domain.exception.DuplicateSpinException;
import org.acme.spin.domain.exception.NoStockException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(DuplicateSpinException.class)
    public ResponseEntity<ApiError> handleDup(DuplicateSpinException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("duplicate_spin", ex.getMessage()));
    }

    @ExceptionHandler(NoStockException.class)
    public ResponseEntity<ApiError> handleGone(NoStockException ex) {
        return ResponseEntity.status(HttpStatus.GONE)
                .body(new ApiError("no_stock", ex.getMessage()));
    }

    @ExceptionHandler({
            IllegalArgumentException.class,
            MethodArgumentNotValidException.class,
            MethodArgumentTypeMismatchException.class,
            MissingRequestHeaderException.class
    })
    public ResponseEntity<ApiError> handleBadRequest(Exception ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiError("bad_request", ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleOther(Exception ex) {
        // В проде можно логировать stacktrace + traceId из MDC (шаг 7)
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiError("internal_error", "Unexpected error"));
    }
}
