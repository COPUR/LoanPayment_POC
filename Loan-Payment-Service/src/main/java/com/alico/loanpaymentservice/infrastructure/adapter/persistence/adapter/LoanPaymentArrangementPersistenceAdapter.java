package com.alico.loanpaymentservice.infrastructure.adapter.persistence.adapter;

import com.alico.loanpaymentservice.domain.model.LoanPaymentArrangement;
import com.alico.loanpaymentservice.domain.port.out.LoanPaymentArrangementRepositoryPort;
import com.alico.loanpaymentservice.infrastructure.adapter.persistence.entity.LoanPaymentArrangementJpaEntity;
import com.alico.loanpaymentservice.infrastructure.adapter.persistence.mapper.LoanPaymentArrangementMapper;
import com.alico.loanpaymentservice.infrastructure.adapter.persistence.repository.SpringDataLoanPaymentArrangementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class LoanPaymentArrangementPersistenceAdapter implements LoanPaymentArrangementRepositoryPort {

    private final SpringDataLoanPaymentArrangementRepository repository;
    private final LoanPaymentArrangementMapper mapper;

    @Override
    public LoanPaymentArrangement save(LoanPaymentArrangement domain) {
        LoanPaymentArrangementJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<LoanPaymentArrangement> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
