package com.theFit.domain.cart.model.dao;

import com.theFit.domain.cart.model.dto.CartItem;
import com.theFit.domain.cart.model.dto.CartProductOption;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface CartDao {

    CartProductOption findProductForUpdate(@Param("productId") Long productId);

    CartProductOption findProductOptionForUpdate(
            @Param("productOptionId") Long productOptionId
    );

    CartItem findByMemberAndProductOptionForUpdate(
            @Param("memberId") Long memberId,
            @Param("productOptionId") Long productOptionId
    );

    int insert(CartItem cartItem);

    int updateQuantity(
            @Param("memberId") Long memberId,
            @Param("cartItemId") Long cartItemId,
            @Param("quantity") Integer quantity
    );

    List<CartItem> findByMemberId(@Param("memberId") Long memberId);

    Long findProductOptionIdByMemberAndCartItemId(
            @Param("memberId") Long memberId,
            @Param("cartItemId") Long cartItemId
    );

    CartItem findForUpdateByMemberAndCartItemId(
            @Param("memberId") Long memberId,
            @Param("cartItemId") Long cartItemId
    );

    CartItem findByMemberAndCartItemId(
            @Param("memberId") Long memberId,
            @Param("cartItemId") Long cartItemId
    );

    int deleteByMemberAndCartItemId(
            @Param("memberId") Long memberId,
            @Param("cartItemId") Long cartItemId
    );

    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
