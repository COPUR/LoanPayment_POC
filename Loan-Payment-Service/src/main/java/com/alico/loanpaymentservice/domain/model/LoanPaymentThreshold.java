package com.alico.loanpaymentservice.domain.model;


import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Getter
@Setter
    public class LoanPaymentThreshold {
    @Setter
    @Getter
            @JdbcTypeCode(SqlTypes.LONG32NVARCHAR)
    private Long id;

            private String thresholdKey;

                private String thresholdValue;
        @Version
                private Long tresholdVersion;

                private String product_code;

                private String description;

                private LocalDateTime createdAt;

                private LocalDateTime updatedAt;


    }

