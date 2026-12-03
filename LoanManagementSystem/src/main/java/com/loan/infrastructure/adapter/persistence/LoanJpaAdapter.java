package com.loan.infrastructure.adapter.persistence;

import com.loan.application.port.out.LoanPort;
import com.loan.domain.entity.Loan;
import com.loan.domain.entity.LoanInstallment;
import com.loan.infrastructure.adapter.persistence.entity.LoanInstallmentJpaEntity;
import com.loan.infrastructure.adapter.persistence.entity.LoanJpaEntity;
import com.loan.infrastructure.adapter.persistence.repository.LoanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class LoanJpaAdapter implements LoanPort {

    private final LoanRepository loanRepository;

    @Override
    public Loan save(Loan loan) {
        LoanJpaEntity entity = toEntity(loan);
        return toDomain(loanRepository.save(entity));
    }

    @Override
    public Optional<Loan> findById(Long id) {
        return loanRepository.findById(id).map(this::toDomain);
    }

    @Override
    public List<Loan> findByCustomerId(Long customerId, Integer numberOfInstallments, Boolean isPaid) {
        Specification<LoanJpaEntity> spec = Specification.where((root, query, cb) -> cb.equal(root.get("customerId"), customerId));
        
        if (numberOfInstallments != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("numberOfInstallment"), numberOfInstallments));
        }
        if (isPaid != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("isPaid"), isPaid));
        }

        return loanRepository.findAll(spec).stream()
                .map(this::toDomain)
                .collect(Collectors.toList());
    }

    private Loan toDomain(LoanJpaEntity entity) {
        return Loan.builder()
                .id(entity.getId())
                .customerId(entity.getCustomerId())
                .loanAmount(entity.getLoanAmount())
                .numberOfInstallment(entity.getNumberOfInstallment())
                .createDate(entity.getCreateDate())
                .isPaid(entity.getIsPaid())
                .installments(entity.getInstallments() == null ? null : entity.getInstallments().stream()
                        .map(this::toInstallmentDomain)
                        .collect(Collectors.toList()))
                .build();
    }

    private LoanInstallment toInstallmentDomain(LoanInstallmentJpaEntity entity) {
        return LoanInstallment.builder()
                .id(entity.getId())
                .loanId(entity.getLoan().getId())
                .amount(entity.getAmount())
                .paidAmount(entity.getPaidAmount())
                .dueDate(entity.getDueDate())
                .paymentDate(entity.getPaymentDate())
                .isPaid(entity.getIsPaid())
                .build();
    }

    private LoanJpaEntity toEntity(Loan domain) {
        LoanJpaEntity entity = LoanJpaEntity.builder()
                .id(domain.getId())
                .customerId(domain.getCustomerId())
                .loanAmount(domain.getLoanAmount())
                .numberOfInstallment(domain.getNumberOfInstallment())
                .createDate(domain.getCreateDate())
                .isPaid(domain.getIsPaid())
                .build();

        if (domain.getInstallments() != null) {
            List<LoanInstallmentJpaEntity> installments = domain.getInstallments().stream()
                    .map(i -> toInstallmentEntity(i, entity))
                    .collect(Collectors.toList());
            entity.setInstallments(installments);
        }

        return entity;
    }

    private LoanInstallmentJpaEntity toInstallmentEntity(LoanInstallment domain, LoanJpaEntity loanEntity) {
        return LoanInstallmentJpaEntity.builder()
                .id(domain.getId())
                .loan(loanEntity)
                .amount(domain.getAmount())
                .paidAmount(domain.getPaidAmount())
                .dueDate(domain.getDueDate())
                .paymentDate(domain.getPaymentDate())
                .isPaid(domain.getIsPaid())
                .build();
    }
}
