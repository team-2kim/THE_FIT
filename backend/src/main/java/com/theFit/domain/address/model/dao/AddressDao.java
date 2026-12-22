package com.theFit.domain.address.model.dao;

import com.theFit.domain.address.model.dto.Address;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface AddressDao {

    List<Address> findAllByMemberId(@Param("memberId") Long memberId);

    Address findByMemberAndAddressId(
            @Param("memberId") Long memberId,
            @Param("addressId") Long addressId
    );

    Address findForUpdateByMemberAndAddressId(
            @Param("memberId") Long memberId,
            @Param("addressId") Long addressId
    );

    int countByMemberId(@Param("memberId") Long memberId);

    int insert(Address address);

    int updateFields(Address address);

    int setDefaultForMember(
            @Param("memberId") Long memberId,
            @Param("addressId") Long addressId
    );

    Address findMostRecentOtherForUpdate(
            @Param("memberId") Long memberId,
            @Param("addressId") Long addressId
    );

    int deleteByMemberAndAddressId(
            @Param("memberId") Long memberId,
            @Param("addressId") Long addressId
    );
}
