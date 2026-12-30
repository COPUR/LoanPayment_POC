package com.alico.loanservice;

import com.alico.loanservice.dto.LoanServicingDtos.*;
import com.alico.loanservice.entity.LoanAgreement;
import com.alico.loanservice.entity.LoanAgreementStatus;
import com.alico.loanservice.entity.LoanCurrency;
import com.alico.loanservice.repository.LoanAgreementRepository;
import com.alico.loanservice.service.LoanServicingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class Elms181LoanServicingEdgeCoverageTest extends AbstractPostgresTest {

    @Autowired
    private LoanServicingService servicingService;

    @Autowired
    private LoanAgreementRepository agreementRepo;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void handlesDisbursementReplayTerminalLoanInvalidInputsAndSuspenseOverflow() throws Exception {
        LoanAgreement closedLoan = new LoanAgreement();
        closedLoan.setAgreementUUID("LN-EDGE-CLOSED");
        closedLoan.setLoanAmount(new BigDecimal("1000.00"));
        closedLoan.setInterestRate(new BigDecimal("10.00"));
        closedLoan.setInstallments(6);
        closedLoan.setLoanCurrency(LoanCurrency.USD);
        closedLoan.setEnumLoanAgreementStatus(LoanAgreementStatus.CLOSED);
        agreementRepo.save(closedLoan);

        mockMvc.perform(post("/api/v1/loan/LN-EDGE-CLOSED/disburse")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionReference\":\"DISB-CLOSED\"}"))
                .andExpect(status().isConflict());

        LoanAgreement activeLoan = new LoanAgreement();
        activeLoan.setAgreementUUID("LN-EDGE-OVER");
        activeLoan.setLoanAmount(new BigDecimal("600.00"));
        activeLoan.setInterestRate(BigDecimal.ZERO);
        activeLoan.setInstallments(6);
        activeLoan.setLoanCurrency(LoanCurrency.USD);
        activeLoan.setEnumLoanAgreementStatus(LoanAgreementStatus.APPROVED);
        agreementRepo.save(activeLoan);

        DisbursementResponse first = servicingService.disburseSingleTranche(
                "LN-EDGE-OVER", new DisbursementRequest("DISB-OVER", "ACC-O", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1)));
        assertThat(first.replayed()).isFalse();
        DisbursementResponse replay = servicingService.disburseSingleTranche(
                "LN-EDGE-OVER", new DisbursementRequest("DISB-OVER", "ACC-O", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1)));
        assertThat(replay.replayed()).isTrue();

        // Explicit installment + overpayment overflow into suspense
        RepaymentResponse over = servicingService.applyRepayment(
                "LN-EDGE-OVER",
                new RepaymentRequest(null, new BigDecimal("700.00"), "USD", LocalDate.of(2026, 2, 1), null),
                "HDR-KEY-OVER");
        assertThat(over.principalAllocated()).isEqualByComparingTo("600.00");
        assertThat(over.suspenseAllocated()).isEqualByComparingTo("100.00");
        assertThat(over.outstandingPrincipal()).isEqualByComparingTo("0.00");

        // Reversal past grace marks installment OVERDUE
        ReversalResponse revPastGrace = servicingService.reversePayment(
                "LN-EDGE-OVER", "HDR-KEY-OVER", new ReversalRequest(LocalDate.of(2026, 2, 15), "bounced"));
        assertThat(revPastGrace.installmentStatus()).isEqualTo("OVERDUE");

        // Invalid inputs return 400
        mockMvc.perform(post("/api/v1/loan/LN-EDGE-OVER/fees")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"installmentNumber\":1,\"feeAmount\":0,\"reason\":\"bad\"}"))
                .andExpect(status().isBadRequest());

        assertThatThrownBy(() -> servicingService.applyRepayment(
                "LN-EDGE-OVER", new RepaymentRequest("", new BigDecimal("10.00"), "USD", LocalDate.now(), 1), ""))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicingService.applyRepayment(
                "LN-EDGE-OVER", new RepaymentRequest("R-BAD-AMT", BigDecimal.ZERO, "USD", LocalDate.now(), 1), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicingService.applyRepayment(
                "LN-EDGE-OVER", new RepaymentRequest("R-BAD-CCY", BigDecimal.TEN, "US", LocalDate.now(), 1), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicingService.reversePayment(
                "LN-EDGE-CLOSED", "HDR-KEY-OVER", new ReversalRequest(LocalDate.now(), "wrong loan")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
