package com.urlcrawler.service;

import com.urlcrawler.config.CrawlProperties;
import com.urlcrawler.entity.CrawlUrl;
import com.urlcrawler.entity.RequestStatus;
import com.urlcrawler.repository.CrawlUrlRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class FileStorageService {

    private final CrawlProperties crawlProperties;
    private final CrawlUrlRepository crawlUrlRepository;

    @Async("fileExecutor")
    @Transactional
    public void saveContent(Long crawlUrlId, Long userRequestId, String url, String content) {
        try {
            String fileLocation = saveContentToFile(crawlUrlId, userRequestId, url, content);
            
            CrawlUrl crawlUrl = crawlUrlRepository.findById(crawlUrlId).orElse(null);
            if (crawlUrl != null) {
                crawlUrl.setFileLocation(fileLocation);
                crawlUrl.setStatus(RequestStatus.COMPLETE);
                crawlUrlRepository.save(crawlUrl);
            }
            
            log.debug("Saved content for URL {} to {}", url, fileLocation);
        } catch (IOException e) {
            log.error("Failed to save content for URL {}: {}", url, e.getMessage(), e);
            // Mark as error in database
            CrawlUrl crawlUrl = crawlUrlRepository.findById(crawlUrlId).orElse(null);
            if (crawlUrl != null) {
                crawlUrl.setStatus(RequestStatus.ERROR);
                crawlUrlRepository.save(crawlUrl);
            }
        }
    }

    private String saveContentToFile(Long crawlUrlId, Long userRequestId, String url, String content) throws IOException {
        Path storageDir = Paths.get(crawlProperties.getStorage().getDirectory());
        Files.createDirectories(storageDir);

        Path requestDir = storageDir.resolve("request-" + userRequestId);
        Files.createDirectories(requestDir);

        String filename = generateFilename(url);
        Path filePath = requestDir.resolve(filename);

        Files.writeString(filePath, content, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

        return filePath.toString();
    }

    private String generateFilename(String url) {
        String extension = ".html";
        
        int lastDot = url.lastIndexOf('.');
        int lastSlash = url.lastIndexOf('/');
        if (lastDot > lastSlash && lastDot > 0) {
            String ext = url.substring(lastDot);
            if (ext.length() <= 10) {
                extension = ext;
            }
        }

        // Use UUID to ensure uniqueness
        String baseName = UUID.randomUUID().toString();
        return baseName + extension;
    }
}

