package com.urlcrawler.service;

import com.urlcrawler.entity.RequestStatus;
import com.urlcrawler.repository.UserRequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.BlockingQueue;

@Service
@RequiredArgsConstructor
@Slf4j
public class CrawlSchedulerService {

    private final UserRequestRepository userRequestRepository;
    private final BlockingQueue<Long> urlQueue;
    private final CrawlWorker crawlWorker;

    @Scheduled(fixedRate = 30000)
    @Async("scheduledExecutor")
    public void scheduleCrawls() {
        try {
            log.debug("Scheduled crawl check started");
            
            LocalDateTime now = LocalDateTime.now();
            // Query NEW tasks and IN_QUEUE tasks (for recovery after server restart)
            // IN_QUEUE means task was in queue but server went down, so we need to re-queue them
            List<Long> userRequestIds = userRequestRepository.findIdsByCrawlAtLessThanAndStatusIn(
                    now,
                    List.of(RequestStatus.NEW, RequestStatus.IN_QUEUE)
            );

            if (userRequestIds.isEmpty()) {
                return;
            }

            log.info("Scheduling {} crawl requests", userRequestIds.size());

            // Add to queue and update status to IN_QUEUE
            int added = 0;
            for (Long id : userRequestIds) {
                try {
                    // Update status to IN_QUEUE before adding to queue
                    updateStatusToInQueue(id);
                    urlQueue.put(id);
                    added++;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    log.error("Interrupted while adding to queue", e);
                    break;
                } catch (Exception e) {
                    log.error("Error updating status for request {}: {}", id, e.getMessage());
                    // Continue with next request
                }
            }

            log.info("Added {} requests to queue (queue size: {})", added, urlQueue.size());

            // Dispatch workers based on queue size
            dispatchWorkers();

        } catch (Exception e) {
            log.error("Error in scheduled crawl processing: {}", e.getMessage(), e);
        }
    }

    @Transactional
    private void updateStatusToInQueue(Long userRequestId) {
        userRequestRepository.findById(userRequestId).ifPresent(userRequest -> {
            // Update to IN_QUEUE if it's NEW or already IN_QUEUE (for recovery)
            if (userRequest.getStatus() == RequestStatus.NEW || userRequest.getStatus() == RequestStatus.IN_QUEUE) {
                userRequest.setStatus(RequestStatus.IN_QUEUE);
                userRequestRepository.save(userRequest);
            }
        });
    }

    private void dispatchWorkers() {
        int queueSize = urlQueue.size();
        if (queueSize == 0) {
            return;
        }

        // Calculate workers needed (1 worker per 50 items, max 20 workers)
        int workersNeeded = Math.min((queueSize / 50) + 1, 20);

        log.debug("Dispatching {} workers for queue size {}", workersNeeded, queueSize);

        for (int i = 0; i < workersNeeded; i++) {
            crawlWorker.processBatch();
        }
    }
}

