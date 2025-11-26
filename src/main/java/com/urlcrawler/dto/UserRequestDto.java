package com.urlcrawler.dto;

import com.urlcrawler.entity.RequestStatus;

import java.time.LocalDateTime;
import java.util.List;

public record UserRequestDto(
        Long id,
        String name,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Long userId,
        RequestStatus status,
        LocalDateTime crawlAt,
        List<CrawlUrlDto> crawlUrls
) {
}

