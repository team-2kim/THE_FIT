package com.theFit.domain.virtualfitting.model.dao;

import com.theFit.domain.virtualfitting.model.dto.VirtualFittingProduct;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRecord;
import com.theFit.domain.virtualfitting.model.dto.VirtualFittingRequestItem;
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

    List<VirtualFittingProduct> findProductsByFittingId(
            @Param("fittingId") Long fittingId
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
