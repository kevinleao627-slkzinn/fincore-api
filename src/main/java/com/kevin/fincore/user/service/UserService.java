package com.kevin.fincore.user.service;

import com.kevin.fincore.user.dto.CreateUserRequest;
import com.kevin.fincore.user.dto.UserResponse;
import com.kevin.fincore.user.entity.User;
import com.kevin.fincore.user.repository.UserRepository;
import com.kevin.fincore.common.exception.EmailRegisteredException;
import com.kevin.fincore.common.exception.UserNotFoundException;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Locale;
import java.util.UUID;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

   @Transactional
    public UserResponse createUser(CreateUserRequest request) {

        String email = normalizeEmail(request.email());

    // Verificação rápida: evita o INSERT no caso comum.
        validateEmailAvailability(email);

        User user = buildUser(request, email);

        try {
        // saveAndFlush força o INSERT agora, dentro do try.
        // Com save(), o INSERT só rodaria no commit e a exceção escaparia do catch.
            User savedUser = userRepository.saveAndFlush(user);
            return UserResponse.fromEntity(savedUser);
        } catch (DataIntegrityViolationException e) {
        // Outra requisição gravou o mesmo e-mail entre a verificação e o INSERT.
            throw new EmailRegisteredException(
                "Já existe um usuário cadastrado com este e-mail."
        );
    }
    }
    @Transactional(readOnly = true)
    public UserResponse getMyProfile(UUID userId) {

        User user = userRepository.findById(userId)
            .orElseThrow(UserNotFoundException::new);

        return new UserResponse(
            user.getId(),
            user.getName(),
            user.getEmail(),
            user.getCreatedAt()
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private void validateEmailAvailability(String email) {
        if (userRepository.existsByEmail(email)) {
           throw new EmailRegisteredException(
            "Já existe um usuário cadastrado com este e-mail."
            );
        }
    }

    private User buildUser(CreateUserRequest request, String email) {

        User user = new User();

        user.setName(request.name().trim());
        user.setEmail(email);
        user.setPasswordHash(
                passwordEncoder.encode(request.password())
        );

        return user;
    }
}
