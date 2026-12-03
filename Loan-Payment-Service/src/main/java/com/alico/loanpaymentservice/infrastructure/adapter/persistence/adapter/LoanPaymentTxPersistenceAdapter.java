package com.alico.loanpaymentservice.infrastructure.adapter.persistence.adapter;

import com.alico.loanpaymentservice.domain.model.LoanPaymentTx;
import com.alico.loanpaymentservice.domain.port.out.LoanPaymentTxRepositoryPort;
import com.alico.loanpaymentservice.infrastructure.adapter.persistence.entity.LoanPaymentTxJpaEntity;
import com.alico.loanpaymentservice.infrastructure.adapter.persistence.mapper.LoanPaymentTxMapper;
import com.alico.loanpaymentservice.infrastructure.adapter.persistence.repository.SpringDataLoanPaymentTxRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class LoanPaymentTxPersistenceAdapter implements LoanPaymentTxRepositoryPort {

    private final SpringDataLoanPaymentTxRepository repository;
    private final LoanPaymentTxMapper mapper;

    @Override
    public LoanPaymentTx save(LoanPaymentTx domain) {
        LoanPaymentTxJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<LoanPaymentTx> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
