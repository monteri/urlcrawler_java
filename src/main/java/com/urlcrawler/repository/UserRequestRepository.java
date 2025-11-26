package com.urlcrawler.repository;

import com.urlcrawler.entity.RequestStatus;
import com.urlcrawler.entity.UserRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface UserRequestRepository extends JpaRepository<UserRequest, Long> {
 
    @EntityGraph(attributePaths = {"crawlUrls"})
    Page<UserRequest> findAll(Pageable pageable);
    
    @EntityGraph(attributePaths = {"crawlUrls"})
    Page<UserRequest> findByUserId(Long userId, Pageable pageable);
    
    @EntityGraph(attributePaths = {"crawlUrls"})
    List<UserRequest> findByUserIdAndStatusInOrderByUpdatedAtAsc(Long userId, List<RequestStatus> statuses);
    
    @EntityGraph(attributePaths = {"crawlUrls"})
    List<UserRequest> findByUserIdAndStatusInOrderByUpdatedAtDesc(Long userId, List<RequestStatus> statuses);
    
    @EntityGraph(attributePaths = {"crawlUrls"})
    List<UserRequest> findByCrawlAtLessThan(LocalDateTime now);

    @Query("SELECT ur.id FROM UserRequest ur " +
           "WHERE ur.crawlAt <= :now " +
           "AND ur.status IN :statuses " +
           "ORDER BY ur.crawlAt ASC")
    List<Long> findIdsByCrawlAtLessThanAndStatusIn(
            @Param("now") LocalDateTime now,
            @Param("statuses") List<RequestStatus> statuses
    );

    @EntityGraph(attributePaths = {"crawlUrls"})
    @Query("SELECT ur FROM UserRequest ur WHERE ur.id = :id")
    java.util.Optional<UserRequest> findByIdWithCrawlUrls(@Param("id") Long id);
}

