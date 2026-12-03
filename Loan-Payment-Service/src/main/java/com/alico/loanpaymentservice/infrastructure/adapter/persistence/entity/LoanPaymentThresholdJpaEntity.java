package com.alico.loanpaymentservice.infrastructure.adapter.persistence.entity;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
    @Table(name = "loan_payment_thresholds")
    public class LoanPaymentThresholdJpaEntity {
    @Setter
    @Getter
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(nullable = false)
    @JdbcTypeCode(SqlTypes.LONG32NVARCHAR)
    private Long id;

    @Column(name = "threshold_key", nullable = false, unique = true)
        private String thresholdKey;

        @Column(name = "threshold_value", nullable = false)
        private String thresholdValue;
        @Version
        @Column(name = "treshold_version", nullable = false)
        private Long tresholdVersion;

        @Column(name = "product_code", nullable = false)
        private String product_code;

        @Column(name = "description")
        private String description;

        @Column(name = "created_at")
        private LocalDateTime createdAt;

        @Column(name = "updated_at")
        private LocalDateTime updatedAt;


    }

