package com.alico.loanservice.infrastructure.adapter.persistence.adapter;

import com.alico.loanservice.domain.model.LoanProduct;
import com.alico.loanservice.domain.port.out.LoanProductRepositoryPort;
import com.alico.loanservice.infrastructure.adapter.persistence.entity.LoanProductJpaEntity;
import com.alico.loanservice.infrastructure.adapter.persistence.mapper.LoanProductMapper;
import com.alico.loanservice.infrastructure.adapter.persistence.repository.SpringDataLoanProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class LoanProductPersistenceAdapter implements LoanProductRepositoryPort {

    private final SpringDataLoanProductRepository repository;
    private final LoanProductMapper mapper;

    @Override
    public LoanProduct save(LoanProduct domain) {
        LoanProductJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<LoanProduct> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
