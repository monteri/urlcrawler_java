package com.urlcrawler.dto;

import java.time.LocalDateTime;
import java.util.List;

public record CreateUserRequestDto(
        String name,
        LocalDateTime crawlAt,
        List<String> urls
) {
}

