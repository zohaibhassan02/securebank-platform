package com.securebank.auth.repository;

import com.securebank.auth.domain.OAuth2Client;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface OAuth2ClientRepository extends MongoRepository<OAuth2Client, String> {

    Optional<OAuth2Client> findByClientId(String clientId);

    boolean existsByClientId(String clientId);
}
