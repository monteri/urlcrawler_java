package com.urlcrawler.service;

import com.urlcrawler.config.CrawlProperties;
import com.urlcrawler.entity.CrawlUrl;
import com.urlcrawler.entity.RequestStatus;
import com.urlcrawler.entity.UserRequest;
import com.urlcrawler.repository.CrawlUrlRepository;
import com.urlcrawler.repository.UserRequestRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
public class CrawlService {

    private final CrawlUrlRepository crawlUrlRepository;
    private final UserRequestRepository userRequestRepository;
    private final CrawlProperties crawlProperties;
    private final HttpClient httpClient;

    public CrawlService(CrawlUrlRepository crawlUrlRepository,
                       UserRequestRepository userRequestRepository,
                       CrawlProperties crawlProperties) {
        this.crawlUrlRepository = crawlUrlRepository;
        this.userRequestRepository = userRequestRepository;
        this.crawlProperties = crawlProperties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(crawlProperties.getTimeout().getSeconds()))
                .build();
    }

    @Transactional
    public void processPendingCrawls() {
        LocalDateTime now = LocalDateTime.now();
        List<CrawlUrl> pendingUrls = crawlUrlRepository.findPendingUrlsToCrawl(
                now,
                RequestStatus.NEW,
                List.of(RequestStatus.NEW, RequestStatus.IN_PROGRESS)
        );

        if (pendingUrls.isEmpty()) {
            return;
        }

        log.info("Processing {} URLs to crawl", pendingUrls.size());

        for (CrawlUrl crawlUrl : pendingUrls) {
            try {
                processUrl(crawlUrl);
            } catch (Exception e) {
                log.error("Error processing URL {}: {}", crawlUrl.getUrl(), e.getMessage(), e);
                markUrlAsError(crawlUrl, e.getMessage());
            }
        }
    }

    private void processUrl(CrawlUrl crawlUrl) throws IOException, InterruptedException {
        log.debug("Processing URL: {}", crawlUrl.getUrl());

        // Mark URL as in progress
        crawlUrl.setStatus(RequestStatus.IN_PROGRESS);
        crawlUrlRepository.save(crawlUrl);

        // Mark UserRequest as in progress if it's NEW
        UserRequest userRequest = crawlUrl.getUserRequest();
        if (userRequest.getStatus() == RequestStatus.NEW) {
            userRequest.setStatus(RequestStatus.IN_PROGRESS);
            userRequestRepository.save(userRequest);
        }

        try {
            // Fetch content
            String content = fetchUrlContent(crawlUrl.getUrl());

            // Save to file
            String fileLocation = saveContentToFile(crawlUrl, content);

            // Update URL with success
            crawlUrl.setStatus(RequestStatus.COMPLETE);
            crawlUrl.setFileLocation(fileLocation);
            crawlUrlRepository.save(crawlUrl);

            log.info("Successfully crawled URL: {} -> {}", crawlUrl.getUrl(), fileLocation);

            // Check if all URLs in the request are complete
            checkAndUpdateUserRequestStatus(userRequest);

        } catch (Exception e) {
            markUrlAsError(crawlUrl, e.getMessage());
            throw e;
        }
    }

    public String fetchUrlContent(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(crawlProperties.getTimeout().getSeconds()))
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() >= 400) {
            throw new IOException("HTTP error: " + response.statusCode() + " for URL: " + url);
        }

        String content = response.body();
        long maxSizeBytes = crawlProperties.getMaxContentSize().getMb() * 1024L * 1024L;
        if (content.length() > maxSizeBytes) {
            throw new IOException("Content too large: " + content.length() + " bytes (max: " + maxSizeBytes + ")");
        }

        return content;
    }

    private String saveContentToFile(CrawlUrl crawlUrl, String content) throws IOException {
        // Create storage directory if it doesn't exist
        Path storageDir = Paths.get(crawlProperties.getStorage().getDirectory());
        Files.createDirectories(storageDir);

        // Create subdirectory for user request
        Path requestDir = storageDir.resolve("request-" + crawlUrl.getUserRequest().getId());
        Files.createDirectories(requestDir);

        // Generate unique filename
        String filename = generateFilename(crawlUrl);
        Path filePath = requestDir.resolve(filename);

        // Write content to file
        Files.writeString(filePath, content, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

        // Return relative path for storage
        return filePath.toString();
    }

    private String generateFilename(CrawlUrl crawlUrl) {
        // Generate a safe filename from URL
        String url = crawlUrl.getUrl();
        String extension = ".html";
        
        // Try to extract extension from URL
        int lastDot = url.lastIndexOf('.');
        int lastSlash = url.lastIndexOf('/');
        if (lastDot > lastSlash && lastDot > 0) {
            String ext = url.substring(lastDot);
            if (ext.length() <= 10) { // Sanity check
                extension = ext;
            }
        }

        // Use UUID to ensure uniqueness
        String baseName = UUID.randomUUID().toString();
        return baseName + extension;
    }

    @Transactional
    private void markUrlAsError(CrawlUrl crawlUrl, String errorMessage) {
        crawlUrl.setStatus(RequestStatus.ERROR);
        crawlUrlRepository.save(crawlUrl);

        // Mark UserRequest as error if all URLs failed
        UserRequest userRequest = crawlUrl.getUserRequest();
        checkAndUpdateUserRequestStatus(userRequest);
    }

    @Transactional
    private void checkAndUpdateUserRequestStatus(UserRequest userRequest) {
        // Reload to get latest state
        UserRequest freshRequest = userRequestRepository.findById(userRequest.getId())
                .orElse(userRequest);

        List<CrawlUrl> allUrls = freshRequest.getCrawlUrls();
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
}

