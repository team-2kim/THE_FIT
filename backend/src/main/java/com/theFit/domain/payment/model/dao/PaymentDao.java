package com.theFit.domain.payment.model.dao;

import com.theFit.domain.payment.model.dto.PaymentRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface PaymentDao {
    PaymentRecord findById(@Param("paymentId") Long paymentId);
    PaymentRecord findByPgOrderId(@Param("pgOrderId") String pgOrderId);
    PaymentRecord findByIdForUpdate(@Param("paymentId") Long paymentId);
    PaymentRecord findActiveByOrderIdForUpdate(@Param("orderId") Long orderId);
    PaymentRecord findLatestByOrderId(@Param("orderId") Long orderId);
    PaymentRecord findLatestByOrderIdForUpdate(@Param("orderId") Long orderId);
    PaymentRecord findDoneByOrderIdForUpdate(@Param("orderId") Long orderId);
    PaymentRecord findByPaymentKey(@Param("paymentKey") String paymentKey);
    int insert(@Param("payment") PaymentRecord payment);
    int markProcessing(@Param("paymentId") Long paymentId, @Param("paymentKey") String paymentKey);
    int markUnknown(@Param("paymentId") Long paymentId);
    int markDone(@Param("paymentId") Long paymentId, @Param("method") String method,
                 @Param("approvedAt") java.time.LocalDateTime approvedAt);
    int markFailed(@Param("paymentId") Long paymentId, @Param("code") String code,
                   @Param("message") String message);
    int incrementReconciliationAttempts(@Param("paymentId") Long paymentId);
    int touchManualReview(@Param("paymentId") Long paymentId);
    int markReadyExpiredForOrder(@Param("orderId") Long orderId);
    int markReadyCanceledForOrder(@Param("orderId") Long orderId);
    int markCanceled(@Param("paymentId") Long paymentId, @Param("canceledAt") java.time.LocalDateTime canceledAt);
    List<Long> findReconciliationCandidates(@Param("staleSeconds") long staleSeconds,
                                            @Param("limit") int limit,
                                            @Param("maxAttempts") int maxAttempts);
    List<Long> findManualReviewIds(@Param("limit") int limit, @Param("maxAttempts") int maxAttempts,
                                   @Param("staleSeconds") long staleSeconds);
}
