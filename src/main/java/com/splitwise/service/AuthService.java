package com.splitwise.service;

import com.splitwise.domain.AppUser;
import com.splitwise.dto.Dtos.AuthResponse;
import com.splitwise.dto.Dtos.LoginRequest;
import com.splitwise.dto.Dtos.RegisterRequest;
import com.splitwise.exception.ApiException;
import com.splitwise.repository.UserRepository;
import com.splitwise.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email)) throw ApiException.conflict("Email is already registered");
        AppUser u = new AppUser();
        u.setName(req.name().trim());
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(req.password()));
        u = users.save(u);
        return new AuthResponse(jwt.generate(u.getId(), u.getEmail()), u.getId(), u.getName(), u.getEmail());
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        AppUser u = users.findByEmail(req.email().trim().toLowerCase(Locale.ROOT))
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password"));
        return new AuthResponse(jwt.generate(u.getId(), u.getEmail()), u.getId(), u.getName(), u.getEmail());
    }
}
