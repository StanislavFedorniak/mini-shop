package com.minishop.common.error;

import java.net.URI;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	private static final String VALIDATION_DETAIL = "Request validation failed";

	private static final URI ABOUT_BLANK = URI.create("about:blank");

	private static final String TYPE_PREFIX = "urn:problem-type:";

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<FieldViolation> errors = ex.getBindingResult().getAllErrors().stream()
				.map(e -> new FieldViolation(
						e instanceof FieldError fe ? fe.getField() : e.getObjectName(),
						e.getDefaultMessage()))
				.toList();
		return validationResponse(ex, errors, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<FieldViolation> errors = ex.getParameterValidationResults().stream()
				.flatMap(r -> r.getResolvableErrors().stream()
						.map(e -> new FieldViolation(r.getMethodParameter().getParameterName(),
								e.getDefaultMessage())))
				.toList();
		return validationResponse(ex, errors, headers, status, request);
	}

	@ExceptionHandler(ValidationException.class)
	ResponseEntity<Object> handleValidation(ValidationException ex, WebRequest request) {
		return validationResponse(ex, ex.getViolations(), new HttpHeaders(), HttpStatus.BAD_REQUEST, request);
	}

	@ExceptionHandler(NotFoundException.class)
	ResponseEntity<Object> handleNotFound(NotFoundException ex, WebRequest request) {
		return problem(ex, HttpStatus.NOT_FOUND, ex.getMessage(), request);
	}

	@ExceptionHandler(BadRequestException.class)
	ResponseEntity<Object> handleBadRequest(BadRequestException ex, WebRequest request) {
		return problem(ex, HttpStatus.BAD_REQUEST, ex.getMessage(), request);
	}

	@ExceptionHandler(ConflictException.class)
	ResponseEntity<Object> handleConflict(ConflictException ex, WebRequest request) {
		return problem(ex, HttpStatus.CONFLICT, ex.getMessage(), request);
	}

	@ExceptionHandler(OptimisticLockingFailureException.class)
	ResponseEntity<Object> handleOptimisticLocking(OptimisticLockingFailureException ex, WebRequest request) {
		return problem(ex, HttpStatus.CONFLICT, "Resource was modified concurrently", request);
	}

	@ExceptionHandler(PreconditionFailedException.class)
	ResponseEntity<Object> handlePreconditionFailed(PreconditionFailedException ex, WebRequest request) {
		return problem(ex, HttpStatus.PRECONDITION_FAILED, ex.getMessage(), request);
	}

	@ExceptionHandler(BadGatewayException.class)
	ResponseEntity<Object> handleBadGateway(BadGatewayException ex, WebRequest request) {
		return problem(ex, HttpStatus.BAD_GATEWAY, ex.getMessage(), request);
	}

	@ExceptionHandler(AuthenticationException.class)
	ResponseEntity<Object> handleAuthentication(AuthenticationException ex, WebRequest request) {
		HttpHeaders headers = new HttpHeaders();
		headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
		HttpStatus status = HttpStatus.UNAUTHORIZED;
		String detail = ex instanceof BadCredentialsException ? ex.getMessage() : "Authentication is required";
		return handleExceptionInternal(ex, ProblemDetail.forStatusAndDetail(status, detail), headers, status,
				request);
	}

	@ExceptionHandler(AccessDeniedException.class)
	ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex, WebRequest request) {
		return problem(ex, HttpStatus.FORBIDDEN, "Access is denied", request);
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
		log.error("Unhandled exception", ex);
		return problem(ex, HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error", request);
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		Object responseBody = body;
		if (responseBody == null && ex instanceof ErrorResponse errorResponse) {
			responseBody = errorResponse.getBody();
		}
		if (responseBody instanceof ProblemDetail problem) {
			HttpStatus status = HttpStatus.resolve(statusCode.value());
			if (status != null && (problem.getType() == null || ABOUT_BLANK.equals(problem.getType()))) {
				problem.setType(URI.create(TYPE_PREFIX + status.name().toLowerCase().replace('_', '-')));
			}
			if (problem.getInstance() == null && request instanceof ServletWebRequest servletRequest) {
				problem.setInstance(URI.create(servletRequest.getRequest().getRequestURI()));
			}
		}
		return super.handleExceptionInternal(ex, responseBody, headers, statusCode, request);
	}

	private ResponseEntity<Object> problem(Exception ex, HttpStatus status, String detail, WebRequest request) {
		return handleExceptionInternal(ex, ProblemDetail.forStatusAndDetail(status, detail),
				new HttpHeaders(), status, request);
	}

	private ResponseEntity<Object> validationResponse(Exception ex, List<FieldViolation> errors,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(status, VALIDATION_DETAIL);
		body.setProperty("errors", errors);
		return handleExceptionInternal(ex, body, headers, status, request);
	}

}
