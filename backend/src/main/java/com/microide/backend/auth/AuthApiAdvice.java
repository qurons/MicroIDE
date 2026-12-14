package com.microide.backend.auth;

import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps auth exceptions to Problem Details (MI-103): {@link UnauthorizedException} → 401, {@link ForbiddenException} → 403. */
@RestControllerAdvice(assignableTypes = AuthController.class)
class AuthApiAdvice {

    @ExceptionHandler(UnauthorizedException.class)
    ProblemDetail handleUnauthorized(UnauthorizedException ex) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Authentication required or token invalid.");
        body.setTitle("Unauthorized");
        body.setType(URI.create("urn:microide:problem:unauthorized"));
        return body;
    }

    @ExceptionHandler(ForbiddenException.class)
    ProblemDetail handleForbidden(ForbiddenException ex) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Access denied.");
        body.setTitle("Forbidden");
        body.setType(URI.create("urn:microide:problem:forbidden"));
        return body;
    }
}
