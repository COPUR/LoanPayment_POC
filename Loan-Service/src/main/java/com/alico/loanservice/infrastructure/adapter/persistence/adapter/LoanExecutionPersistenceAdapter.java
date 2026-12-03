package com.alico.loanservice.infrastructure.adapter.persistence.adapter;

import com.alico.loanservice.domain.model.LoanExecution;
import com.alico.loanservice.domain.port.out.LoanExecutionRepositoryPort;
import com.alico.loanservice.infrastructure.adapter.persistence.entity.LoanExecutionJpaEntity;
import com.alico.loanservice.infrastructure.adapter.persistence.mapper.LoanExecutionMapper;
import com.alico.loanservice.infrastructure.adapter.persistence.repository.SpringDataLoanExecutionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class LoanExecutionPersistenceAdapter implements LoanExecutionRepositoryPort {

    private final SpringDataLoanExecutionRepository repository;
    private final LoanExecutionMapper mapper;

    @Override
    public LoanExecution save(LoanExecution domain) {
        LoanExecutionJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<LoanExecution> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
