package com.securebank.transaction.web;

import com.securebank.transaction.service.TransferExceptions.RecipientNotFoundException;
import com.securebank.transaction.service.TransferExceptions.SelfTransferException;
import com.securebank.transaction.service.TransferExceptions.TransferNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.reactive.function.client.WebClientException;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Maps service/web exceptions to RFC 7807 {@code application/problem+json} responses.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String BASE_TYPE = "https://securebank.com/problems/";

    @ExceptionHandler(RecipientNotFoundException.class)
    public ProblemDetail handleRecipientNotFound(RecipientNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Recipient not found", ex.getMessage(), "recipient-not-found");
    }

    @ExceptionHandler(TransferNotFoundException.class)
    public ProblemDetail handleTransferNotFound(TransferNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Transfer not found", ex.getMessage(), "transfer-not-found");
    }

    @ExceptionHandler(SelfTransferException.class)
    public ProblemDetail handleSelfTransfer(SelfTransferException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "Invalid transfer", ex.getMessage(), "self-transfer");
    }

    @ExceptionHandler(WebClientException.class)
    public ProblemDetail handleUpstreamFailure(WebClientException ex) {
        log.error("Recipient lookup against auth-service failed", ex);
        return problem(HttpStatus.BAD_GATEWAY, "Upstream unavailable",
                "Could not validate the recipient right now; please retry", "upstream-unavailable");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Validation failed",
                "One or more fields are invalid", "validation-error");
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        problem.setProperty("errors", errors);
        return problem;
    }

    private ProblemDetail problem(HttpStatus status, String title, String detail, String typeSuffix) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setType(URI.create(BASE_TYPE + typeSuffix));
        return problem;
    }
}
