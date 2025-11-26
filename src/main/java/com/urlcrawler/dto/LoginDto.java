package com.urlcrawler.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginDto(
        @NotBlank(message = "Name is required")
        String name,
        
        @NotBlank(message = "Password is required")
        String password
) {
}

