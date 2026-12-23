package com.alico.loanpaymentservice.controller;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
    public class GlobalExceptionHandler {

        @ExceptionHandler(org.springframework.dao.OptimisticLockingFailureException.class)
        public ResponseEntity<String> handleOptimisticLock(OptimisticLockingFailureException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("Data conflict: " + e.getMessage());
        }

        @ExceptionHandler(IllegalArgumentException.class)
        public ResponseEntity<String> handleBadRequest(IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
        @ExceptionHandler(DuplicateKeyException.class)
        public ResponseEntity<String> handleDuplicateKey(DuplicateKeyException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("Duplicate key: " + e.getMessage());
        }

        @ExceptionHandler(DataIntegrityViolationException.class)
        public ResponseEntity<String> handleDataIntegrityViolation(DataIntegrityViolationException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("Conflict: " + e.getMostSpecificCause().getMessage());
        }
      
    }