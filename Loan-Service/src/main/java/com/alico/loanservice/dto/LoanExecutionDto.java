package com.alico.loanservice.dto;

import com.alico.loanservice.entity.LoanAgreementStatus;
import com.alico.loanservice.entity.LoanCurrency;
import com.alico.loanservice.validation.ValidInstallments;
import io.micrometer.common.lang.Nullable;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;


@Getter
@Setter
@Builder
public class LoanExecutionDto {
    @NotNull(message = "executionUUID cannot be null")
    private String executionUUID;    // optional: if provided, used for idempotency

    @NotNull(message = "enumLoanAgreementStatus cannot be null")
    private LoanAgreementStatus enumLoanExecutionStatus;

    @NotNull(message = "version cannot be null")
    private Long loanExecutionVersion;

    @Nullable//(message = "disbursementDate can be null");
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private String disbursementDate;

    @NotNull(message = "agreementUUID cannot be null")
    private String agreementUUID;
}