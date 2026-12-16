package cm.domeni.agriparcelle.api.error;

import cm.domeni.agriparcelle.domain.exception.AccountAlreadyExistsException;
import cm.domeni.agriparcelle.domain.exception.CropCycleNotFoundException;
import cm.domeni.agriparcelle.domain.exception.CropNotFoundException;
import cm.domeni.agriparcelle.domain.exception.CulturalStageNotFoundException;
import cm.domeni.agriparcelle.domain.exception.DomainException;
import cm.domeni.agriparcelle.domain.exception.FarmNotFoundException;
import cm.domeni.agriparcelle.domain.exception.ForbiddenOperationException;
import cm.domeni.agriparcelle.domain.exception.InvalidCredentialsException;
import cm.domeni.agriparcelle.domain.exception.InvalidParcelGeometryException;
import cm.domeni.agriparcelle.domain.exception.InvalidRefreshTokenException;
import cm.domeni.agriparcelle.domain.exception.ParcelNotFoundException;
import cm.domeni.agriparcelle.domain.exception.ParcelOverlapException;
import cm.domeni.agriparcelle.domain.exception.StagePhotoLimitExceededException;
import cm.domeni.agriparcelle.domain.exception.StagePhotoTooLargeException;
import cm.domeni.agriparcelle.domain.exception.StorageException;
import cm.domeni.agriparcelle.domain.exception.StorageUnavailableException;
import cm.domeni.agriparcelle.domain.exception.UnsupportedStagePhotoFormatException;
import cm.domeni.agriparcelle.domain.exception.UserNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiExceptionHandler {
  private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);
  private static final String VALIDATION_ERROR_CODE = "AGRIPARCELLE-400-VALIDATION";
  private static final String DOMAIN_ERROR_CODE = "AGRIPARCELLE-400-001";
  private static final String RESOURCE_NOT_FOUND_ERROR_CODE = "AGRIPARCELLE-404-000";
  private static final String INTERNAL_ERROR_CODE = "AGRIPARCELLE-500-001";
  private static final String ACCESS_DENIED_ERROR_CODE = "AGRIPARCELLE-403-002";
  private static final String UNAUTHENTICATED_ERROR_CODE = "AGRIPARCELLE-401-000";

  @ExceptionHandler({
    ParcelNotFoundException.class,
    FarmNotFoundException.class,
    UserNotFoundException.class,
    CropNotFoundException.class,
    CropCycleNotFoundException.class,
    CulturalStageNotFoundException.class
  })
  public ResponseEntity<ApiError> handleNotFound(
      DomainException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(buildError(exception.getCode(), exception.getMessage(), request));
  }

  @ExceptionHandler({InvalidCredentialsException.class, InvalidRefreshTokenException.class})
  public ResponseEntity<ApiError> handleUnauthorized(
      DomainException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(buildError(exception.getCode(), exception.getMessage(), request));
  }

  @ExceptionHandler({ForbiddenOperationException.class, AccessDeniedException.class})
  public ResponseEntity<ApiError> handleForbidden(Exception exception, HttpServletRequest request) {
    String code =
        exception instanceof DomainException domainException
            ? domainException.getCode()
            : ACCESS_DENIED_ERROR_CODE;
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
        .body(buildError(code, exception.getMessage(), request));
  }

  @ExceptionHandler(AuthenticationException.class)
  public ResponseEntity<ApiError> handleAuthentication(
      AuthenticationException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(buildError(UNAUTHENTICATED_ERROR_CODE, exception.getMessage(), request));
  }

  @ExceptionHandler(AccountAlreadyExistsException.class)
  public ResponseEntity<ApiError> handleAccountAlreadyExists(
      AccountAlreadyExistsException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(buildError(exception.getCode(), exception.getMessage(), request));
  }

  @ExceptionHandler(ParcelOverlapException.class)
  public ResponseEntity<ApiError> handleParcelOverlap(
      ParcelOverlapException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            buildError(
                exception.getCode(),
                exception.getMessage(),
                request,
                exception.getConflictingParcelId()));
  }

  @ExceptionHandler(InvalidParcelGeometryException.class)
  public ResponseEntity<ApiError> handleInvalidGeometry(
      InvalidParcelGeometryException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
        .body(buildError(exception.getCode(), exception.getMessage(), request));
  }

  @ExceptionHandler(StagePhotoLimitExceededException.class)
  public ResponseEntity<ApiError> handlePhotoLimitExceeded(
      StagePhotoLimitExceededException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(buildError(exception.getCode(), exception.getMessage(), request));
  }

  @ExceptionHandler(StagePhotoTooLargeException.class)
  public ResponseEntity<ApiError> handlePhotoTooLarge(
      StagePhotoTooLargeException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
        .body(buildError(exception.getCode(), exception.getMessage(), request));
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<ApiError> handleMaxUploadSizeExceeded(
      MaxUploadSizeExceededException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
        .body(
            buildError(
                StagePhotoTooLargeException.CODE, "uploaded file exceeds maximum size", request));
  }

  @ExceptionHandler(UnsupportedStagePhotoFormatException.class)
  public ResponseEntity<ApiError> handleUnsupportedPhotoFormat(
      UnsupportedStagePhotoFormatException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
        .body(buildError(exception.getCode(), exception.getMessage(), request));
  }

  @ExceptionHandler(StorageUnavailableException.class)
  public ResponseEntity<ApiError> handleStorageUnavailable(
      StorageUnavailableException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(buildError(exception.getCode(), exception.getMessage(), request));
  }

  @ExceptionHandler(StorageException.class)
  public ResponseEntity<ApiError> handleStorageException(
      StorageException exception, HttpServletRequest request) {
    LOGGER.error("Object storage failure for path {}", request.getRequestURI(), exception);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(buildError(exception.getCode(), exception.getMessage(), request));
  }

  @ExceptionHandler(DomainException.class)
  public ResponseEntity<ApiError> handleDomainException(
      DomainException exception, HttpServletRequest request) {
    String code =
        Optional.ofNullable(exception.getCode())
            .filter(value -> !value.isBlank())
            .orElse(DOMAIN_ERROR_CODE);
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(buildError(code, exception.getMessage(), request));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiError> handleValidationException(
      MethodArgumentNotValidException exception, HttpServletRequest request) {
    String message =
        exception.getBindingResult().getFieldErrors().stream()
            .findFirst()
            .map(fieldError -> fieldError.getField() + " " + fieldError.getDefaultMessage())
            .orElse("request validation failed");
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(buildError(VALIDATION_ERROR_CODE, message, request));
  }

  @ExceptionHandler(ConstraintViolationException.class)
  public ResponseEntity<ApiError> handleConstraintViolationException(
      ConstraintViolationException exception, HttpServletRequest request) {
    String message =
        exception.getConstraintViolations().stream()
            .findFirst()
            .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
            .orElse("request validation failed");
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(buildError(VALIDATION_ERROR_CODE, message, request));
  }

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    MethodArgumentTypeMismatchException.class,
    MissingServletRequestPartException.class
  })
  public ResponseEntity<ApiError> handleMalformedRequest(
      Exception exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(buildError(VALIDATION_ERROR_CODE, "request payload is malformed", request));
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ApiError> handleNoResourceFoundException(
      NoResourceFoundException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(buildError(RESOURCE_NOT_FOUND_ERROR_CODE, "resource not found", request));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiError> handleUnhandledException(
      Exception exception, HttpServletRequest request) {
    LOGGER.error("Unhandled exception for path {}", request.getRequestURI(), exception);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(buildError(INTERNAL_ERROR_CODE, "internal server error", request));
  }

  private ApiError buildError(String code, @Nullable String message, HttpServletRequest request) {
    return buildError(code, message, request, null);
  }

  private ApiError buildError(
      String code,
      @Nullable String message,
      HttpServletRequest request,
      @Nullable UUID conflictingParcelId) {
    String resolvedMessage =
        Optional.ofNullable(message).filter(value -> !value.isBlank()).orElse("unexpected error");
    return new ApiError(
        code,
        resolvedMessage,
        Instant.now(),
        request.getRequestURI(),
        resolveTraceId(request),
        conflictingParcelId);
  }

  private String resolveTraceId(HttpServletRequest request) {
    return Optional.ofNullable(MDC.get("traceId"))
        .filter(value -> !value.isBlank())
        .or(
            () ->
                Optional.ofNullable(request.getHeader("X-Request-Id"))
                    .filter(value -> !value.isBlank()))
        .orElseGet(() -> UUID.randomUUID().toString());
  }
}
