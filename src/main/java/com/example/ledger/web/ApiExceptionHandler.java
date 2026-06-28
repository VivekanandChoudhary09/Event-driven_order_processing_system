package com.example.ledger.web;

import com.example.ledger.domain.InsufficientFundsException;
import com.example.ledger.domain.LedgerException;
import com.example.ledger.domain.OptimisticLedgerLockException;
import com.example.ledger.domain.UnbalancedTransactionException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(UnbalancedTransactionException.class)
    ProblemDetail unbalanced(UnbalancedTransactionException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, ex);
    }

    @ExceptionHandler(InsufficientFundsException.class)
    ProblemDetail insufficientFunds(InsufficientFundsException ex) {
        return problem(HttpStatus.CONFLICT, ex);
    }

    @ExceptionHandler(OptimisticLedgerLockException.class)
    ProblemDetail optimisticLock(OptimisticLedgerLockException ex) {
        return problem(HttpStatus.CONFLICT, ex);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException ex) {
        ProblemDetail detail = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        detail.setTitle("Invalid request");
        detail.setDetail(ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .orElse("Request validation failed."));
        return detail;
    }

    private ProblemDetail problem(HttpStatus status, LedgerException ex) {
        ProblemDetail detail = ProblemDetail.forStatus(status);
        detail.setTitle(ex.getClass().getSimpleName());
        detail.setDetail(ex.getMessage());
        return detail;
    }
}
