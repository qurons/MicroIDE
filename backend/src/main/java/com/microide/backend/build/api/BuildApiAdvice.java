package com.microide.backend.build.api;

import com.microide.backend.build.BuildException;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps {@link BuildException} kinds to RFC 9457 Problem Details statuses (MI-114), reusing the shared
 *  correlation-id/timestamp envelope from {@code ApiExceptionHandler}. */
@RestControllerAdvice
class BuildApiAdvice {

    @ExceptionHandler(BuildException.class)
    ProblemDetail handleBuild(BuildException ex) {
        HttpStatus status = switch (ex.kind()) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INVALID_TRANSITION -> HttpStatus.CONFLICT;
            case VALIDATION -> HttpStatus.BAD_REQUEST;
        };
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, switch (ex.kind()) {
            case NOT_FOUND -> "Build not found.";
            case INVALID_TRANSITION -> "Build state transition is not allowed.";
            case VALIDATION -> "Invalid build request.";
        });
        body.setTitle(status.getReasonPhrase());
        body.setType(URI.create("urn:microide:problem:build." + ex.kind().name().toLowerCase()));
        return body;
    }
}
