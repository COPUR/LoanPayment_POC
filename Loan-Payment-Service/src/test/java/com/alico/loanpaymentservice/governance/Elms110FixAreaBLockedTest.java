package com.alico.loanpaymentservice.governance;

import com.alico.loanpaymentservice.controller.LoanPaymentsController;
import com.alico.loanpaymentservice.dto.LoanPaymentArrangementCreateRequestDto;
import com.alico.loanpaymentservice.dto.SubmitPaymentRequestDto;
import com.alico.loanpaymentservice.service.LoanPaymentService;
import com.alico.loanpaymentservice.service.LoanPaymentThresholdService;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Locked governance test for ELMS-110 (Fix Area B: RULE-DB-02 BigDecimal monetary precision & GP-08 controller dedup).
 * Committed read-only (chmod 444) before any fix; never edited afterwards.
 */
class Elms110FixAreaBLockedTest {

    private static final List<String> CONTROLLER_FILES = List.of(
            "Loan-Payment-Service/src/main/java/com/alico/loanpaymentservice/controller/LoanPaymentsController.java",
            "Loan-Payment-Service/src/main/java/com/alico/loanpaymentservice/controller/v1/LoanPaymentsController.java"
    );

    private static Path repoRoot() {
        Path cwd = Path.of("").toAbsolutePath();
        if (Files.exists(cwd.resolve("Loan-Payment-Service"))) {
            return cwd;
        }
        return cwd.getParent();
    }

    @Test
    void controllersMustNotUseDoubleForMonetaryThresholds() throws Exception {
        Path root = repoRoot();
        for (String rel : CONTROLLER_FILES) {
            String src = Files.readString(root.resolve(rel));
            assertThat(src)
                    .as("[BLOCKER][RULE-DB-02] %s must not use Double.parseDouble", rel)
                    .doesNotContain("Double.parseDouble");
            assertThat(src)
                    .as("[BLOCKER][RULE-DB-02] %s must not use doubleValue()", rel)
                    .doesNotContain("doubleValue()");
        }
    }

    @Test
    void unversionedControllerIsDeduplicatedByExtendingV1Controller() {
        assertThat(com.alico.loanpaymentservice.controller.v1.LoanPaymentsController.class)
                .as("[STANDARD][GP-08] Unversioned LoanPaymentsController must extend v1.LoanPaymentsController")
                .isAssignableFrom(LoanPaymentsController.class);
    }

    @Test
    void exactBigDecimalThresholdRejectsOneCentAboveHighPrecisionLimit() {
        LoanPaymentService loanPaymentService = mock(LoanPaymentService.class);
        LoanPaymentThresholdService thresholdService = mock(LoanPaymentThresholdService.class);
        when(thresholdService.getThresholdValue("MAX_LOANPAYMENT_TOTAL", "DEFAULT_PRODUCT"))
                .thenReturn("1000000000000000.00");
        when(thresholdService.getThresholdValue("MAX_ONE_TIME_PAY", "DEFAULT_PRODUCT"))
                .thenReturn("1000000000000000.00");

        LoanPaymentsController controller = new LoanPaymentsController(loanPaymentService, thresholdService);

        LoanPaymentArrangementCreateRequestDto createDto = new LoanPaymentArrangementCreateRequestDto();
        createDto.setLoanAgreementUUID("loan-1");
        createDto.setTotalAmount(new BigDecimal("1000000000000000.01"));
        createDto.setInstallmentSize(1);
        assertThatThrownBy(() -> controller.createArrangement(createDto))
                .isInstanceOf(ResponseStatusException.class);

        SubmitPaymentRequestDto payDto = new SubmitPaymentRequestDto();
        payDto.setArrangementUUID("arr-1");
        payDto.setPayAmount(new BigDecimal("1000000000000000.01"));
        assertThatThrownBy(() -> controller.submitPayment(payDto, null, null))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void gherkinFeatureExists() {
        assertThat(repoRoot().resolve("docs/features/lend/adm/10_loanpayment_poc_gp_fix_b_outbox_kafka.feature"))
                .exists();
    }
}
