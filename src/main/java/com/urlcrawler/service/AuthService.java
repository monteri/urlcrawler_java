package com.urlcrawler.service;

import com.urlcrawler.dto.LoginDto;
import com.urlcrawler.dto.RegisterDto;
import com.urlcrawler.entity.User;
import com.urlcrawler.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Transactional
    public String register(RegisterDto dto) {
        if (userRepository.existsByName(dto.name())) {
            throw new IllegalArgumentException("Username already exists");
        }

        User user = new User();
        user.setName(dto.name());
        user.setPassword(passwordEncoder.encode(dto.password()));

        User savedUser = userRepository.save(user);
        return jwtService.generateToken(savedUser.getId(), savedUser.getName());
    }

    @Transactional(readOnly = true)
    public String login(LoginDto dto) {
        User user = userRepository.findByName(dto.name())
                .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));

        if (!passwordEncoder.matches(dto.password(), user.getPassword())) {
            throw new IllegalArgumentException("Invalid credentials");
        }

        return jwtService.generateToken(user.getId(), user.getName());
    }
}

