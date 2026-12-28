package com.example.aftersale.aftersale;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;

@Mapper
public interface AfterSaleMapper extends BaseMapper<AfterSale> {
    @Select("SELECT * FROM after_sale WHERE id = #{id} FOR UPDATE")
    AfterSale selectByIdForUpdate(@Param("id") Long id);

    @Select("SELECT COALESCE(SUM(refund_amount), 0) FROM after_sale WHERE order_id = #{orderId} AND status = 'SUBMITTED' AND id <> #{excludeId}")
    BigDecimal sumSubmittedAmountExcluding(@Param("orderId") Long orderId, @Param("excludeId") Long excludeId);
}
