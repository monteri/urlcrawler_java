package com.urlcrawler.repository;

import com.urlcrawler.entity.CrawlUrl;
import com.urlcrawler.entity.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CrawlUrlRepository extends JpaRepository<CrawlUrl, Long> {
    
    @Query("SELECT cu FROM CrawlUrl cu " +
           "JOIN cu.userRequest ur " +
           "WHERE ur.crawlAt <= :now " +
           "AND cu.status = :status " +
           "AND ur.status IN :requestStatuses " +
           "ORDER BY cu.createdAt ASC")
    List<CrawlUrl> findPendingUrlsToCrawl(
            @Param("now") java.time.LocalDateTime now,
            @Param("status") RequestStatus status,
            @Param("requestStatuses") List<RequestStatus> requestStatuses
    );
}

