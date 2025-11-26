package com.urlcrawler.dto;

import com.urlcrawler.entity.RequestStatus;

import java.time.LocalDateTime;

public record CrawlUrlDto(
        Long id,
        String url,
        RequestStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String fileLocation
) {
}

