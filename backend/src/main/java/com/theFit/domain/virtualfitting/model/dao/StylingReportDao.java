package com.theFit.domain.virtualfitting.model.dao;

import com.theFit.domain.virtualfitting.model.dto.StylingReportRecord;
import com.theFit.domain.virtualfitting.model.dto.StylingReportWorkItem;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingProduct;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StylingReportDao {
    StylingReportRecord findByFittingId(@Param("fittingId") Long fittingId);

    StylingReportRecord findByFittingIdForUpdate(@Param("fittingId") Long fittingId);

    int insert(StylingReportRecord report);

    int retryFailed(
            @Param("reportId") Long reportId,
            @Param("requestId") String requestId
    );

    List<StylingReportWorkItem> findPendingWorkItems(@Param("limit") int limit);

    int claimPending(
            @Param("reportId") Long reportId,
            @Param("requestId") String requestId
    );

    int complete(StylingReportRecord report);

    int fail(
            @Param("reportId") Long reportId,
            @Param("requestId") String requestId,
            @Param("errorCode") String errorCode
    );

    int failStale(
            @Param("staleMinutes") int staleMinutes,
            @Param("errorCode") String errorCode
    );

    List<VirtualFittingProduct> findProductsForReport(@Param("fittingId") Long fittingId);
}
