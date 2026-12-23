package com.theFit.domain.order.model.dao;

import com.theFit.domain.order.model.dto.Delivery;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DeliveryDao {
    Delivery findByOrderId(@Param("orderId") Long orderId);

    Delivery findByOrderIdForUpdate(@Param("orderId") Long orderId);

    int insertPreparingIfAbsent(@Param("orderId") Long orderId);

    int markCanceled(@Param("orderId") Long orderId);
}
