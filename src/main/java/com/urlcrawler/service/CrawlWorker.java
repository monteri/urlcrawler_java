package com.urlcrawler.service;

import com.urlcrawler.entity.CrawlUrl;
import com.urlcrawler.entity.RequestStatus;
import com.urlcrawler.entity.UserRequest;
import com.urlcrawler.repository.CrawlUrlRepository;
import com.urlcrawler.repository.UserRequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;

@Service
@RequiredArgsConstructor
@Slf4j
public class CrawlWorker {

    private final BlockingQueue<Long> urlQueue;
    private final UserRequestRepository userRequestRepository;
    private final CrawlUrlRepository crawlUrlRepository;
    private final CrawlService crawlService;
    private final FileStorageService fileStorageService;

    private static final int BATCH_SIZE = 50;
    private static final long DEFAULT_DELAY_MS = 200; // Politeness delay between requests
    private static final int MAX_RETRIES = 3;

    @Async("crawlerExecutor")
    @Transactional
    public void processBatch() {
        List<Long> batch = new ArrayList<>(BATCH_SIZE);

        // Collect up to BATCH_SIZE items from queue
        urlQueue.drainTo(batch, BATCH_SIZE);

        if (batch.isEmpty()) {
            return;
        }

        log.info("Processing batch of {} user requests", batch.size());

        for (Long userRequestId : batch) {
            try {
                crawlUserRequest(userRequestId);
            } catch (Exception e) {
                log.error("Error crawling request {}", userRequestId, e);
                handleFailure(userRequestId, e);
            }
        }
    }

    @Transactional
    private void crawlUserRequest(Long userRequestId) throws Exception {
        // Use EntityGraph to eagerly load crawlUrls to avoid LazyInitializationException
        UserRequest userRequest = userRequestRepository.findByIdWithCrawlUrls(userRequestId)
                .orElseThrow(() -> new IllegalArgumentException("UserRequest not found: " + userRequestId));

        // Mark UserRequest as IN_PROGRESS when consumed from queue
        if (userRequest.getStatus() == RequestStatus.IN_QUEUE || userRequest.getStatus() == RequestStatus.NEW) {
            userRequest.setStatus(RequestStatus.IN_PROGRESS);
            userRequestRepository.save(userRequest);
        }

        List<CrawlUrl> crawlUrls = userRequest.getCrawlUrls();
        if (crawlUrls == null || crawlUrls.isEmpty()) {
            log.warn("UserRequest {} has no URLs to crawl", userRequestId);
            return;
        }

        String lastDomain = null;
        for (CrawlUrl crawlUrl : crawlUrls) {
            // Skip if already processed
            if (crawlUrl.getStatus() == RequestStatus.COMPLETE) {
                continue;
            }

            // Skip if max retries reached
            if (crawlUrl.getRetryCount() != null && crawlUrl.getRetryCount() >= MAX_RETRIES) {
                if (crawlUrl.getStatus() != RequestStatus.ERROR) {
                    crawlUrl.setStatus(RequestStatus.ERROR);
                    crawlUrlRepository.save(crawlUrl);
                }
                continue;
            }

            try {
                crawlAndStore(crawlUrl);

                // Politeness: respect rate limits per domain
                String currentDomain = extractDomain(crawlUrl.getUrl());
                if (lastDomain != null && lastDomain.equals(currentDomain)) {
                    Thread.sleep(DEFAULT_DELAY_MS);
                }
                lastDomain = currentDomain;

            } catch (Exception e) {
                log.error("Error crawling URL {}: {}", crawlUrl.getUrl(), e.getMessage());
                handleUrlFailure(crawlUrl, e);
            }
        }

        // Check and update UserRequest status
        updateUserRequestStatus(userRequest);
    }

    private void crawlAndStore(CrawlUrl crawlUrl) throws Exception {
        // Mark URL as in progress
        crawlUrl.setStatus(RequestStatus.IN_PROGRESS);
        crawlUrlRepository.save(crawlUrl);

        try {
            String content = crawlService.fetchUrlContent(crawlUrl.getUrl());

            fileStorageService.saveContent(
                    crawlUrl.getId(),
                    crawlUrl.getUserRequest().getId(),
                    crawlUrl.getUrl(),
                    content
            );

            log.debug("Successfully crawled URL: {}", crawlUrl.getUrl());

        } catch (Exception e) {
            throw e;
        }
    }

    @Transactional
    private void handleUrlFailure(CrawlUrl crawlUrl, Exception e) {
        int retryCount = crawlUrl.getRetryCount() != null ? crawlUrl.getRetryCount() : 0;

        if (retryCount < MAX_RETRIES) {
            // Schedule retry
            crawlUrl.setRetryCount(retryCount + 1);
            crawlUrl.setStatus(RequestStatus.NEW);
            // Could update crawlAt to future time for delayed retry
            log.info("Scheduling retry {} for URL {}", retryCount + 1, crawlUrl.getUrl());
        } else {
            crawlUrl.setStatus(RequestStatus.ERROR);
            log.error("Max retries reached for URL {}", crawlUrl.getUrl());
        }

        crawlUrlRepository.save(crawlUrl);
    }

    @Transactional
    private void handleFailure(Long userRequestId, Exception e) {
        // Use EntityGraph to eagerly load crawlUrls
        UserRequest userRequest = userRequestRepository.findByIdWithCrawlUrls(userRequestId).orElse(null);
        if (userRequest != null) {
            // Check if all URLs failed
            boolean allFailed = userRequest.getCrawlUrls().stream()
                    .allMatch(url -> url.getStatus() == RequestStatus.ERROR);
            if (allFailed) {
                userRequest.setStatus(RequestStatus.ERROR);
                userRequestRepository.save(userRequest);
            }
        }
    }

    @Transactional
    private void updateUserRequestStatus(UserRequest userRequest) {
        // Reload to get latest state with crawlUrls
        UserRequest freshRequest = userRequestRepository.findByIdWithCrawlUrls(userRequest.getId())
                .orElse(userRequest);

        List<CrawlUrl> allUrls = freshRequest.getCrawlUrls();
        if (allUrls.isEmpty()) {
            return;
        }

        long completed = allUrls.stream()
                .filter(url -> url.getStatus() == RequestStatus.COMPLETE)
                .count();
        long errors = allUrls.stream()
                .filter(url -> url.getStatus() == RequestStatus.ERROR)
                .count();
        long inProgress = allUrls.stream()
                .filter(url -> url.getStatus() == RequestStatus.IN_PROGRESS)
                .count();

        // Update status based on URL states
        if (completed == allUrls.size()) {
            freshRequest.setStatus(RequestStatus.COMPLETE);
        } else if (errors == allUrls.size()) {
            freshRequest.setStatus(RequestStatus.ERROR);
        } else if (inProgress > 0 || completed > 0) {
            freshRequest.setStatus(RequestStatus.IN_PROGRESS);
        }

        userRequestRepository.save(freshRequest);
    }

    private String extractDomain(String url) {
        try {
            URI uri = URI.create(url);
            return uri.getHost();
        } catch (Exception e) {
            return "unknown";
        }
    }
}

