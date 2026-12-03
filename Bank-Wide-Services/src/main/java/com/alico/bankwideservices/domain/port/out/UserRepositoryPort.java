package com.alico.bankwideservices.domain.port.out;

import com.alico.bankwideservices.domain.model.User;

public interface UserRepositoryPort {
    User save(User domain);
    java.util.Optional<User> findById(Long id);
    void deleteById(Long id);
}
