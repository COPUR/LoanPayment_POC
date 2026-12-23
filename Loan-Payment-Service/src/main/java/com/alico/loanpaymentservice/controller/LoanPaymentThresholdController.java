package com.alico.loanpaymentservice.controller;

import com.alico.loanpaymentservice.dto.CreateThresholdRequestDto;
import com.alico.loanpaymentservice.service.LoanPaymentThresholdService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * RESTful controller for LoanPaymentThreshold management,
 * with GET, POST, PUT endpoints.
 */
@RestController
@RequestMapping({"/loan-payment/thresholds", "/api/v1/loan-payment/thresholds"})
public class LoanPaymentThresholdController {

    @Autowired
    private LoanPaymentThresholdService thresholdService;

    // -----------------------------------------------------------
    // 1) GET an existing threshold's value by key and productCode as query params
    // -----------------------------------------------------------
    @GetMapping("/{productCode}/{key}")
    public ResponseEntity<String> getValue(@PathVariable String productCode,
                                           @PathVariable String key) {
        String value = thresholdService.getThresholdValue(key, productCode);
        if (value == null) {
            return ResponseEntity.notFound().build(); // 404
        }
        return ResponseEntity.ok(value); // 200
    }

    // -----------------------------------------------------------
    // 2) POST to create a new threshold record in the DB
    // -----------------------------------------------------------
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public ResponseEntity<?> createThreshold(@RequestBody CreateThresholdRequestDto request) {
        try {
            thresholdService.createThreshold(request);
            return ResponseEntity.status(HttpStatus.CREATED).build(); // 201
        } catch (DuplicateKeyException e) {
            // If the thresholdKey+productCode already exist, we respond 409
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body("Threshold already exists for key='"
                            + request.getThresholdKey()
                            + "' and productCode='"
                            + request.getProductCode() + "'.");
        } catch (IllegalArgumentException e) {
            // Some other validation error => 400
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // -----------------------------------------------------------
    // 3) PUT to update threshold value by key and productCode in the DB
    // -----------------------------------------------------------
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{productCode}/{key}")
    public ResponseEntity<?> updateValue(@PathVariable String productCode,
                                         @PathVariable String key,
                                         @RequestParam String newValue,
                                         @RequestParam Long newVersion) {
        try {
            thresholdService.updateThresholdValue(key, productCode, newValue, newVersion);
            return ResponseEntity.ok().build(); // 200
        } catch (IllegalArgumentException e) {
            // e.g. invalid version or product code => 400
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (OptimisticLockingFailureException ex) {
            // concurrency conflict => 409
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body("Another update changed this threshold. Please retry.");
        } catch (ResponseStatusException ex) {
            // 404 or other status
            return ResponseEntity.status(ex.getStatusCode()).body(ex.getReason());
        }
    }

}