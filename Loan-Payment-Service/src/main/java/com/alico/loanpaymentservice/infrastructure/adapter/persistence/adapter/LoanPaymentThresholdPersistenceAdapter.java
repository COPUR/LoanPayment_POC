package com.alico.loanpaymentservice.infrastructure.adapter.persistence.adapter;

import com.alico.loanpaymentservice.domain.model.LoanPaymentThreshold;
import com.alico.loanpaymentservice.domain.port.out.LoanPaymentThresholdRepositoryPort;
import com.alico.loanpaymentservice.infrastructure.adapter.persistence.entity.LoanPaymentThresholdJpaEntity;
import com.alico.loanpaymentservice.infrastructure.adapter.persistence.mapper.LoanPaymentThresholdMapper;
import com.alico.loanpaymentservice.infrastructure.adapter.persistence.repository.SpringDataLoanPaymentThresholdRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class LoanPaymentThresholdPersistenceAdapter implements LoanPaymentThresholdRepositoryPort {

    private final SpringDataLoanPaymentThresholdRepository repository;
    private final LoanPaymentThresholdMapper mapper;

    @Override
    public LoanPaymentThreshold save(LoanPaymentThreshold domain) {
        LoanPaymentThresholdJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<LoanPaymentThreshold> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
