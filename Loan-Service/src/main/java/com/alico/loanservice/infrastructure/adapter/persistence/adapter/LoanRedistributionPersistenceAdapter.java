package com.alico.loanservice.infrastructure.adapter.persistence.adapter;

import com.alico.loanservice.domain.model.LoanRedistribution;
import com.alico.loanservice.domain.port.out.LoanRedistributionRepositoryPort;
import com.alico.loanservice.infrastructure.adapter.persistence.entity.LoanRedistributionJpaEntity;
import com.alico.loanservice.infrastructure.adapter.persistence.mapper.LoanRedistributionMapper;
import com.alico.loanservice.infrastructure.adapter.persistence.repository.SpringDataLoanRedistributionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class LoanRedistributionPersistenceAdapter implements LoanRedistributionRepositoryPort {

    private final SpringDataLoanRedistributionRepository repository;
    private final LoanRedistributionMapper mapper;

    @Override
    public LoanRedistribution save(LoanRedistribution domain) {
        LoanRedistributionJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<LoanRedistribution> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
