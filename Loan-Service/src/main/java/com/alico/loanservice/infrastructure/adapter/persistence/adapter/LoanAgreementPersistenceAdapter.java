package com.alico.loanservice.infrastructure.adapter.persistence.adapter;

import com.alico.loanservice.domain.model.LoanAgreement;
import com.alico.loanservice.domain.port.out.LoanAgreementRepositoryPort;
import com.alico.loanservice.infrastructure.adapter.persistence.entity.LoanAgreementJpaEntity;
import com.alico.loanservice.infrastructure.adapter.persistence.mapper.LoanAgreementMapper;
import com.alico.loanservice.infrastructure.adapter.persistence.repository.SpringDataLoanAgreementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class LoanAgreementPersistenceAdapter implements LoanAgreementRepositoryPort {

    private final SpringDataLoanAgreementRepository repository;
    private final LoanAgreementMapper mapper;

    @Override
    public LoanAgreement save(LoanAgreement domain) {
        LoanAgreementJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<LoanAgreement> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
