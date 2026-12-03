package com.alico.bankwideservices.domain.port.out;

import com.alico.bankwideservices.domain.model.Role;

public interface RoleRepositoryPort {
    Role save(Role domain);
    java.util.Optional<Role> findById(Long id);
    void deleteById(Long id);
}
