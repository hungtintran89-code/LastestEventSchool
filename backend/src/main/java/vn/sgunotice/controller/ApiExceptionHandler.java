package vn.sgunotice.controller;

import jakarta.persistence.PersistenceException;
import java.net.URI;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import vn.sgunotice.dto.ProblemView;
import vn.sgunotice.service.FacultyNotFoundException;
import vn.sgunotice.service.InvalidRequestException;

/**
 * Translates validation, routing, and storage failures into safe RFC 9457 Problem JSON without ever
 * leaking stack traces, SQL queries, or internal exception details.
 */
@RestControllerAdvice
public class ApiExceptionHandler {
  @ExceptionHandler(vn.sgunotice.service.OperationException.class)
  public ResponseEntity<ProblemView> handleOperation(vn.sgunotice.service.OperationException ex) {
    ResponseEntity.BodyBuilder builder =
        ResponseEntity.status(ex.status()).contentType(PROBLEM_JSON);
    if (ex.status() == 429) {
      builder.header(HttpHeaders.RETRY_AFTER, "900");
    }
    return builder.body(
        new ProblemView(
            URI.create("https://sgunotice.invalid/problems/operation"),
            "Operation could not be completed",
            ex.status(),
            "Check the safe error code and source status.",
            ex.code()));
  }

  @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
  public ResponseEntity<ProblemView> handleInvalidBody(Exception ex) {
    return problem(
        HttpStatus.BAD_REQUEST,
        new ProblemView(
            INVALID_REQUEST_TYPE,
            "Invalid request body",
            400,
            "The request body is invalid.",
            "INVALID_BODY"),
        null);
  }

  private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);
  private static final MediaType PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON;

  private static final URI INVALID_REQUEST_TYPE =
      URI.create("https://sgunotice.invalid/problems/invalid-request");
  private static final URI NOT_FOUND_TYPE =
      URI.create("https://sgunotice.invalid/problems/not-found");
  private static final URI METHOD_NOT_ALLOWED_TYPE =
      URI.create("https://sgunotice.invalid/problems/method-not-allowed");
  private static final URI STORAGE_UNAVAILABLE_TYPE =
      URI.create("https://sgunotice.invalid/problems/storage-unavailable");
  private static final URI INTERNAL_ERROR_TYPE =
      URI.create("https://sgunotice.invalid/problems/internal-error");

  @ExceptionHandler(InvalidRequestException.class)
  public ResponseEntity<ProblemView> handleInvalidRequest(InvalidRequestException ex) {
    return problem(
        HttpStatus.BAD_REQUEST,
        new ProblemView(ex.getType(), ex.getTitle(), 400, ex.getMessage(), ex.getCode()),
        null);
  }

  @ExceptionHandler({
    MethodArgumentTypeMismatchException.class,
    MissingServletRequestParameterException.class,
    ServletRequestBindingException.class
  })
  public ResponseEntity<ProblemView> handleBadRequest(Exception ex) {
    return problem(
        HttpStatus.BAD_REQUEST,
        new ProblemView(
            INVALID_REQUEST_TYPE,
            "Invalid request parameter",
            400,
            "One or more query parameters are invalid.",
            "INVALID_PARAMETER"),
        null);
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<ProblemView> handleMethodNotAllowed(
      HttpRequestMethodNotSupportedException ex) {
    HttpHeaders headers = new HttpHeaders();
    Set<HttpMethod> supported = ex.getSupportedHttpMethods();
    if (supported != null && !supported.isEmpty()) {
      String allow =
          supported.stream().map(HttpMethod::name).sorted().collect(Collectors.joining(", "));
      headers.set(HttpHeaders.ALLOW, allow);
    }
    return problem(
        HttpStatus.METHOD_NOT_ALLOWED,
        new ProblemView(
            METHOD_NOT_ALLOWED_TYPE,
            "Method not allowed",
            405,
            "HTTP method is not supported on this read-only endpoint.",
            "METHOD_NOT_ALLOWED"),
        headers);
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ProblemView> handleNotFound(NoResourceFoundException ex) {
    return problem(
        HttpStatus.NOT_FOUND,
        new ProblemView(
            NOT_FOUND_TYPE,
            "Not found",
            404,
            "The requested resource does not exist.",
            "NOT_FOUND"),
        null);
  }

  @ExceptionHandler(FacultyNotFoundException.class)
  public ResponseEntity<ProblemView> handleFacultyNotFound(FacultyNotFoundException ex) {
    return problem(
        HttpStatus.NOT_FOUND,
        new ProblemView(
            NOT_FOUND_TYPE, "Faculty not found", 404, ex.getMessage(), "FACULTY_NOT_FOUND"),
        null);
  }

  @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
  public ResponseEntity<ProblemView> handleNotAcceptable(HttpMediaTypeNotAcceptableException ex) {
    return problem(
        HttpStatus.NOT_ACCEPTABLE,
        new ProblemView(
            URI.create("https://sgunotice.invalid/problems/not-acceptable"),
            "Not acceptable",
            406,
            "This API provides JSON responses.",
            "NOT_ACCEPTABLE"),
        null);
  }

  @ExceptionHandler({
    DataAccessException.class,
    PersistenceException.class,
    TransactionException.class
  })
  public ResponseEntity<ProblemView> handleStorageUnavailable(Exception ex) {
    LOG.error("Storage unavailable while handling public read request", ex);
    return problem(
        HttpStatus.SERVICE_UNAVAILABLE,
        new ProblemView(
            STORAGE_UNAVAILABLE_TYPE,
            "Storage unavailable",
            503,
            "Notice storage is temporarily unavailable.",
            "STORAGE_UNAVAILABLE"),
        null);
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ProblemView> handleUnexpected(Exception ex) {
    LOG.error("Unexpected failure while handling request", ex);
    return problem(
        HttpStatus.INTERNAL_SERVER_ERROR,
        new ProblemView(
            INTERNAL_ERROR_TYPE,
            "Internal server error",
            500,
            "An unexpected error occurred.",
            "INTERNAL_ERROR"),
        null);
  }

  private static ResponseEntity<ProblemView> problem(
      HttpStatus status, ProblemView body, HttpHeaders extraHeaders) {
    ResponseEntity.BodyBuilder builder = ResponseEntity.status(status).contentType(PROBLEM_JSON);
    if (extraHeaders != null) {
      builder.headers(extraHeaders);
    }
    return builder.body(body);
  }
}
