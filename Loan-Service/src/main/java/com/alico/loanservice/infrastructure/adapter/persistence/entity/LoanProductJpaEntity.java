package com.alico.loanservice.infrastructure.adapter.persistence.entity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "loan_product")
public class LoanProductJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="product_id", unique=true, nullable=false)
    private String productId;

    @Lob
    private String ruleset; // JSON or text describing product rules


}