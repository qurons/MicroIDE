package com.microide.backend.auth;

import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps auth exceptions to RFC 9457 Problem Details (MI-103):
 * {@link UnauthorizedException} → 401, {@link ForbiddenException} → 403,
 * {@link AuthConflictException} → 409, {@link IllegalArgumentException} → 400.
 */
@RestControllerAdvice(assignableTypes = AuthController.class)
class AuthApiAdvice {

    @ExceptionHandler(UnauthorizedException.class)
    ProblemDetail handleUnauthorized(UnauthorizedException ex) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Authentication required or credentials invalid.");
        body.setTitle("Unauthorized");
        body.setType(URI.create("urn:microide:problem:unauthorized"));
        return body;
    }

    @ExceptionHandler(ForbiddenException.class)
    ProblemDetail handleForbidden(ForbiddenException ex) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage() != null ? ex.getMessage() : "Access denied.");
        body.setTitle("Forbidden");
        body.setType(URI.create("urn:microide:problem:forbidden"));
        return body;
    }

    @ExceptionHandler(AuthConflictException.class)
    ProblemDetail handleConflict(AuthConflictException ex) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        body.setTitle("Conflict");
        body.setType(URI.create("urn:microide:problem:conflict"));
        return body;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail handleBadRequest(IllegalArgumentException ex) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        body.setTitle("Invalid Request");
        body.setType(URI.create("urn:microide:problem:validation"));
        return body;
    }
}
