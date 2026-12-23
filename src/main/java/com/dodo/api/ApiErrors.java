package com.dodo.api;

import com.dodo.common.ConflictException;
import com.dodo.common.InvalidInputException;
import com.dodo.common.NotFoundException;
import com.dodo.payment.PaymentOutcomeUnknownException;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns errors into answers in the standard problem format (RFC 9457). */
@RestControllerAdvice
class ApiErrors extends ResponseEntityExceptionHandler {

    @ExceptionHandler
    ProblemDetail notFound(NotFoundException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, error.getMessage());
    }

    @ExceptionHandler
    ProblemDetail invalid(InvalidInputException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, error.getMessage());
    }

    @ExceptionHandler
    ProblemDetail conflict(ConflictException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, error.getMessage());
    }

    @ExceptionHandler
    ProblemDetail refusedByDatabase(DataIntegrityViolationException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "This contradicts something already saved");
    }

    @ExceptionHandler
    ProblemDetail changedMeanwhile(ConcurrencyFailureException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Somebody else changed this, try again");
    }

    @ExceptionHandler
    ProblemDetail bankDidNotAnswer(PaymentOutcomeUnknownException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "The bank did not answer. Try again, nobody will be charged twice.");
    }

    /** The same answer for an unknown email and a wrong password. */
    @ExceptionHandler
    ProblemDetail signInFailed(AuthenticationException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Wrong email or password");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException error,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> fields = new TreeMap<>();
        error.getBindingResult().getFieldErrors()
                .forEach(field -> fields.put(field.getField(), field.getDefaultMessage()));
        error.getBody().setProperty("fields", fields);
        return handleExceptionInternal(error, error.getBody(), headers, status, request);
    }
}
