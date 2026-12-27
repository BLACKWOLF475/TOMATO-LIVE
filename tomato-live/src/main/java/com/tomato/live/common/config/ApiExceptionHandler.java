package com.tomato.live.common.config;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(ApiNotFoundException.class)
    ResponseEntity<?> notFound(ApiNotFoundException e){return response(HttpStatus.NOT_FOUND,e.getMessage());}
    @ExceptionHandler(AuthenticationFailureException.class)
    ResponseEntity<?> authenticationFailure(AuthenticationFailureException e){return response(HttpStatus.UNAUTHORIZED,e.getMessage());}
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<?> accessDenied(AccessDeniedException e){return response(HttpStatus.FORBIDDEN,"Access denied");}
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<?> validation(MethodArgumentNotValidException e){return response(HttpStatus.BAD_REQUEST,"Request validation failed");}
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<?> badRequest(IllegalArgumentException e){return response(HttpStatus.BAD_REQUEST,e.getMessage());}
    @ExceptionHandler(UnauthorizedWebhookException.class)
    ResponseEntity<?> unauthorized(UnauthorizedWebhookException e){return response(HttpStatus.UNAUTHORIZED,e.getMessage());}
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<?> conflict(DataIntegrityViolationException e){return response(HttpStatus.CONFLICT,"Request conflicts with existing data");}
    @ExceptionHandler(Exception.class)
    ResponseEntity<?> internal(Exception e){return response(HttpStatus.INTERNAL_SERVER_ERROR,"Unexpected server error");}
    private ResponseEntity<?> response(HttpStatus status,String message){return ResponseEntity.status(status).body(Map.of("timestamp",Instant.now().toString(),"status",status.value(),"error",message));}
}
