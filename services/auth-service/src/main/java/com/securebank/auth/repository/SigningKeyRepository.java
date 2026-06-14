package com.securebank.auth.repository;

import com.securebank.auth.domain.SigningKey;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface SigningKeyRepository extends MongoRepository<SigningKey, String> {

    Optional<SigningKey> findByActiveTrue();

    Optional<SigningKey> findByKid(String kid);

    List<SigningKey> findAllByOrderByCreatedAtDesc();
}
