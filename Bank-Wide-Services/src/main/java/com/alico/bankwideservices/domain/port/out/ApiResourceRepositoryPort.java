package com.alico.bankwideservices.domain.port.out;

import com.alico.bankwideservices.domain.model.ApiResource;

public interface ApiResourceRepositoryPort {
    ApiResource save(ApiResource domain);
    java.util.Optional<ApiResource> findById(Long id);
    void deleteById(Long id);
}
