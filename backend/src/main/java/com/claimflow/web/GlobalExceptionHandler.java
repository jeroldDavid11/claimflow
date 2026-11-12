package com.claimflow.web;

import com.claimflow.common.BadRequestException;
import com.claimflow.common.IncompleteException;
import com.claimflow.common.NotFoundException;
import com.claimflow.common.InvalidStateException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/// Turns exceptions into short, generic error responses. Details are logged on the server only.
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /// Bad input: a wrong parameter value, a missing parameter, an unreadable body, or a failed validation.
    ///
    /// @param exception the validation error
    /// @return 400 with a generic message
    @ExceptionHandler({
        HandlerMethodValidationException.class,
        MethodArgumentNotValidException.class,
        MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class,
        HttpMessageNotReadableException.class,
        BadRequestException.class,
        MissingServletRequestPartException.class,
        MultipartException.class,
        ConstraintViolationException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse badRequest(Exception exception) {
        log.debug("Bad request: {}", exception.getClass().getSimpleName());
        return new ErrorResponse("The request is not valid.");
    }

    /// The user is signed in but not allowed to do this.
    ///
    /// @param exception the access error
    /// @return 403 with a generic message
    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorResponse forbidden(AccessDeniedException exception) {
        return new ErrorResponse("You do not have access to this.");
    }

    /// No such record, or one the user may not see (the same answer, so nobody can probe for other records).
    ///
    /// @param exception the not-found error
    /// @return 404 with a generic message
    @ExceptionHandler(NotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse recordNotFound(NotFoundException exception) {
        log.debug("Not found: {}", exception.getMessage());
        return new ErrorResponse("Not found.");
    }

    /// The record's status does not allow the change (e.g. someone else changed it first).
    ///
    /// @param exception the status error
    /// @return 409 with a generic message
    @ExceptionHandler(InvalidStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse invalidState(InvalidStateException exception) {
        log.info("Refused: {}", exception.getMessage());
        return new ErrorResponse("This cannot be changed in its current status. Please reload it.");
    }

    /// The record or decision is missing something; the problems tell the user what to fix.
    ///
    /// @param exception the problems
    /// @return 422 with the problems
    @ExceptionHandler(IncompleteException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
    public ValidationErrorResponse incomplete(IncompleteException exception) {
        return new ValidationErrorResponse("Please fix the items listed.", exception.getProblems());
    }

    /// No such address.
    ///
    /// @param exception the not-found error
    /// @return 404 with a generic message
    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse notFound(NoResourceFoundException exception) {
        return new ErrorResponse("Not found.");
    }

    /// An upload bigger than the server accepts at all.
    ///
    /// @param exception the size error
    /// @return 413 with a generic message
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.CONTENT_TOO_LARGE)
    public ErrorResponse uploadTooLarge(MaxUploadSizeExceededException exception) {
        return new ErrorResponse("The file is too big.");
    }

    /// The address exists but not for this HTTP method.
    ///
    /// @param exception the method error
    /// @return 405 with a generic message
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    @ResponseStatus(HttpStatus.METHOD_NOT_ALLOWED)
    public ErrorResponse methodNotAllowed(HttpRequestMethodNotSupportedException exception) {
        return new ErrorResponse("This action is not supported.");
    }

    /// Anything else: logged in full on the server, generic message to the caller.
    ///
    /// @param exception the unexpected error
    /// @return 500 with a generic message
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponse unexpected(Exception exception) {
        log.atError().setCause(exception).log("Unexpected error");
        return new ErrorResponse("Something went wrong. Please try again.");
    }
}
