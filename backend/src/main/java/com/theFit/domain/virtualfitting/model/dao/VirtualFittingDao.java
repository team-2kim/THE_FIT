package com.theFit.domain.virtualfitting.model.dao;

import com.theFit.domain.virtualfitting.model.dto.VirtualFittingProduct;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRequestItem;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface VirtualFittingDao {

    int insert(VirtualFittingRecord fitting);

    int insertProducts(@Param("products") List<VirtualFittingProduct> products);

    VirtualFittingRecord findByMemberAndId(
            @Param("memberId") Long memberId,
            @Param("fittingId") Long fittingId
    );

    VirtualFittingRecord findByMemberAndIdForUpdate(
            @Param("memberId") Long memberId,
            @Param("fittingId") Long fittingId
    );

    VirtualFittingRecord findById(@Param("fittingId") Long fittingId);

    int markSaved(@Param("memberId") Long memberId, @Param("fittingId") Long fittingId);

    int markUnsaved(@Param("memberId") Long memberId, @Param("fittingId") Long fittingId);

    int softDelete(@Param("memberId") Long memberId, @Param("fittingId") Long fittingId);

    String findActiveStylingReportStatusForUpdate(@Param("fittingId") Long fittingId);

    List<VirtualFittingRecord> findSavedFittings(
            @Param("memberId") Long memberId,
            @Param("offset") long offset,
            @Param("size") int size
    );

    long countSavedFittings(@Param("memberId") Long memberId);

    List<VirtualFittingProduct> findProductsByFittingId(
            @Param("fittingId") Long fittingId
    );

    List<VirtualFittingProduct> findProductsByFittingIds(
            @Param("fittingIds") List<Long> fittingIds
    );

    List<VirtualFittingRequestItem> findActiveRequestItems(
            @Param("memberId") Long memberId
    );

    Long lockAdmissionGate();

    int countActiveFittings();

    List<Long> findPendingFittingIds(@Param("limit") int limit);

    int claimPending(@Param("fittingId") Long fittingId);

    int markCompleted(
            @Param("fittingId") Long fittingId,
            @Param("resultImageKey") String resultImageKey,
            @Param("modelVersion") String modelVersion
    );

    int markFailed(
            @Param("fittingId") Long fittingId,
            @Param("errorCode") String errorCode
    );

    int markStaleFailed(@Param("staleMinutes") int staleMinutes,
                        @Param("errorCode") String errorCode);
}
