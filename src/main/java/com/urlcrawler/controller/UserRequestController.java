package com.urlcrawler.controller;

import com.urlcrawler.dto.CreateUserRequestDto;
import com.urlcrawler.dto.UserRequestDto;
import com.urlcrawler.service.UserRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/user-requests")
@RequiredArgsConstructor
public class UserRequestController {

    private final UserRequestService userRequestService;

    @GetMapping
    public ResponseEntity<Page<UserRequestDto>> getAllUserRequests(
            @PageableDefault(size = 20) Pageable pageable,
            Authentication authentication) {
        Long userId = getUserIdFromAuthentication(authentication);
        Page<UserRequestDto> userRequests = userRequestService.getAllUserRequests(pageable, userId);
        return ResponseEntity.ok(userRequests);
    }

    @PostMapping
    public ResponseEntity<UserRequestDto> createUserRequest(
            @RequestBody CreateUserRequestDto dto,
            Authentication authentication) {
        Long userId = getUserIdFromAuthentication(authentication);
        UserRequestDto created = userRequestService.createUserRequest(dto, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/active")
    public ResponseEntity<List<UserRequestDto>> getActiveUserRequests(Authentication authentication) {
        Long userId = getUserIdFromAuthentication(authentication);
        List<UserRequestDto> activeRequests = userRequestService.getActiveUserRequests(userId);
        return ResponseEntity.ok(activeRequests);
    }

    @GetMapping("/completed")
    public ResponseEntity<List<UserRequestDto>> getCompletedUserRequests(Authentication authentication) {
        Long userId = getUserIdFromAuthentication(authentication);
        List<UserRequestDto> completedRequests = userRequestService.getCompletedUserRequests(userId);
        return ResponseEntity.ok(completedRequests);
    }

    private Long getUserIdFromAuthentication(Authentication authentication) {
        if (authentication == null || authentication.getPrincipal() == null) {
            throw new IllegalStateException("User not authenticated");
        }
        return (Long) authentication.getPrincipal();
    }
}

