package com.theFit.domain.order.model.dao;

import com.theFit.domain.order.model.dto.OrderCancellation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface OrderCancellationDao {
    OrderCancellation findByOrderAndRequestForUpdate(@Param("orderId") Long orderId,
                                                      @Param("requestId") String requestId);
    OrderCancellation findActiveByOrderForUpdate(@Param("orderId") Long orderId);
    OrderCancellation findLatestByOrder(@Param("orderId") Long orderId);
    OrderCancellation findById(@Param("cancellationId") Long cancellationId);
    OrderCancellation findByIdForUpdate(@Param("cancellationId") Long cancellationId);
    int insert(@Param("cancellation") OrderCancellation cancellation);
    int completeUnpaid(@Param("cancellationId") Long cancellationId);
    int completePaid(@Param("cancellationId") Long cancellationId,
                     @Param("transactionKey") String transactionKey);
    int markFailed(@Param("cancellationId") Long cancellationId,
                   @Param("code") String code, @Param("message") String message);
    int markUnknown(@Param("cancellationId") Long cancellationId,
                    @Param("code") String code, @Param("message") String message);
    int claimForReconciliation(@Param("cancellationId") Long cancellationId,
                               @Param("staleSeconds") long staleSeconds, @Param("maxAttempts") int maxAttempts);
    int touchManualReview(@Param("cancellationId") Long cancellationId);
    List<Long> findReconciliationCandidates(@Param("staleSeconds") long staleSeconds,
                                            @Param("limit") int limit, @Param("maxAttempts") int maxAttempts);
    List<Long> findManualReviewIds(@Param("staleSeconds") long staleSeconds,
                                   @Param("limit") int limit, @Param("maxAttempts") int maxAttempts);
}
