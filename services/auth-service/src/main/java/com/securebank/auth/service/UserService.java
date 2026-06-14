package com.securebank.auth.service;

import com.securebank.auth.domain.AuthEventType;
import com.securebank.auth.domain.User;
import com.securebank.auth.repository.UserRepository;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

/**
 * User lifecycle: registration, password change, lookups, and admin listing.
 */
@Service
public class UserService {

    private static final Set<String> DEFAULT_ROLES = Set.of("USER");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthEventService authEvents;
    private final Clock clock;

    public UserService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       AuthEventService authEvents,
                       Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authEvents = authEvents;
        this.clock = clock;
    }

    public User register(String email, String rawPassword) {
        String normalizedEmail = email.trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateEmailException(normalizedEmail);
        }
        User user = User.newUser(normalizedEmail, passwordEncoder.encode(rawPassword), DEFAULT_ROLES, Instant.now(clock));
        User saved = userRepository.save(user);
        authEvents.record(AuthEventType.USER_REGISTERED, saved.id().toHexString(), null,
                Map.of("email", saved.email()));
        return saved;
    }

    public User getByEmail(String email) {
        return userRepository.findByEmail(email.trim().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + email));
    }

    public User getById(String id) {
        return userRepository.findById(new ObjectId(id))
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
    }

    public void changePassword(String email, String currentPassword, String newPassword) {
        User user = getByEmail(email);
        if (!passwordEncoder.matches(currentPassword, user.passwordHash())) {
            throw new InvalidPasswordException();
        }
        userRepository.save(user.withPasswordHash(passwordEncoder.encode(newPassword)));
    }

    public Page<User> listUsers(Pageable pageable) {
        return userRepository.findAllBy(pageable);
    }
}
