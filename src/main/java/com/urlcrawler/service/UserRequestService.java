package com.urlcrawler.service;

import com.urlcrawler.dto.CreateUserRequestDto;
import com.urlcrawler.dto.CrawlUrlDto;
import com.urlcrawler.dto.UserRequestDto;
import com.urlcrawler.entity.CrawlUrl;
import com.urlcrawler.entity.RequestStatus;
import com.urlcrawler.entity.UserRequest;
import com.urlcrawler.repository.UserRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserRequestService {

    private final UserRequestRepository userRequestRepository;

    @Transactional(readOnly = true)
    public Page<UserRequestDto> getAllUserRequests(Pageable pageable, Long userId) {
        return userRequestRepository.findByUserId(userId, pageable)
                .map(this::mapToDto);
    }

    @Transactional
    public UserRequestDto createUserRequest(CreateUserRequestDto dto, Long userId) {
        UserRequest userRequest = new UserRequest();
        userRequest.setName(dto.name());
        userRequest.setUserId(userId);
        userRequest.setStatus(RequestStatus.NEW);
        userRequest.setCrawlAt(dto.crawlAt());

        // Create CrawlUrl for each URL
        if (dto.urls() != null && !dto.urls().isEmpty()) {
            for (String url : dto.urls()) {
                CrawlUrl crawlUrl = new CrawlUrl();
                crawlUrl.setUrl(url);
                crawlUrl.setStatus(RequestStatus.NEW);
                crawlUrl.setUserRequest(userRequest);
                userRequest.getCrawlUrls().add(crawlUrl);
            }
        }

        UserRequest saved = userRequestRepository.save(userRequest);
        return mapToDto(saved);
    }

    @Transactional(readOnly = true)
    public List<UserRequestDto> getActiveUserRequests(Long userId) {
        return userRequestRepository.findByUserIdAndStatusInOrderByUpdatedAtAsc(
                userId, List.of(RequestStatus.NEW, RequestStatus.IN_QUEUE, RequestStatus.IN_PROGRESS))
                .stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<UserRequestDto> getCompletedUserRequests(Long userId) {
        return userRequestRepository.findByUserIdAndStatusInOrderByUpdatedAtDesc(
                userId, List.of(RequestStatus.ERROR, RequestStatus.COMPLETE))
                .stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    private UserRequestDto mapToDto(UserRequest userRequest) {
        return new UserRequestDto(
                userRequest.getId(),
                userRequest.getName(),
                userRequest.getCreatedAt(),
                userRequest.getUpdatedAt(),
                userRequest.getUserId(),
                userRequest.getStatus(),
                userRequest.getCrawlAt(),
                userRequest.getCrawlUrls().stream()
                        .map(this::mapCrawlUrlToDto)
                        .collect(Collectors.toList())
        );
    }

    private CrawlUrlDto mapCrawlUrlToDto(CrawlUrl crawlUrl) {
        return new CrawlUrlDto(
                crawlUrl.getId(),
                crawlUrl.getUrl(),
                crawlUrl.getStatus(),
                crawlUrl.getCreatedAt(),
                crawlUrl.getUpdatedAt(),
                crawlUrl.getFileLocation()
        );
    }
}

