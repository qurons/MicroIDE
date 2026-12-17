package com.microide.backend.project;

import com.microide.backend.auth.ForbiddenException;
import com.microide.backend.auth.UnauthorizedException;
import java.net.URI;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps project/auth errors to Problem Details (MI-140): 404 not-found, 400 bad checksum, 401/403 auth. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = ProjectController.class)
class ProjectApiAdvice {

    @ExceptionHandler(ProjectNotFoundException.class)
    ProblemDetail notFound(ProjectNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Not Found", "urn:microide:problem:project.not_found", "Project not found.");
    }

    @ExceptionHandler(InvalidChecksumException.class)
    ProblemDetail badChecksum(InvalidChecksumException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Bad Request", "urn:microide:problem:project.checksum", "Source checksum mismatch.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Bad Request", "urn:microide:problem:project.validation", ex.getMessage());
    }

    @ExceptionHandler(UnauthorizedException.class)
    ProblemDetail unauthorized(UnauthorizedException ex) {
        return problem(HttpStatus.UNAUTHORIZED, "Unauthorized", "urn:microide:problem:unauthorized", "Authentication required.");
    }

    @ExceptionHandler(ForbiddenException.class)
    ProblemDetail forbidden(ForbiddenException ex) {
        return problem(HttpStatus.FORBIDDEN, "Forbidden", "urn:microide:problem:forbidden", "Access denied.");
    }

    private ProblemDetail problem(HttpStatus status, String title, String type, String detail) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
        body.setTitle(title);
        body.setType(URI.create(type));
        return body;
    }
}
