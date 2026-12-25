package com.alico.loanpaymentservice.controller;

import com.alico.loanpaymentservice.service.LoanPaymentService;
import com.alico.loanpaymentservice.service.LoanPaymentThresholdService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Legacy unversioned route alias preserving {@code /payment/loan} API compatibility
 * by delegating directly to {@link com.alico.loanpaymentservice.controller.v1.LoanPaymentsController}.
 */
@RestController
@RequestMapping("/payment/loan")
public class LoanPaymentsController
        extends com.alico.loanpaymentservice.controller.v1.LoanPaymentsController {

    public LoanPaymentsController(LoanPaymentService service, LoanPaymentThresholdService thresholdService) {
        super(service, thresholdService);
    }
}
