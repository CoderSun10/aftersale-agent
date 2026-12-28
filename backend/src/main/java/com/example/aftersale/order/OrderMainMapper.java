package com.example.aftersale.order;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface OrderMainMapper extends BaseMapper<OrderMain> {
    @Select("SELECT * FROM order_main WHERE id = #{id} FOR UPDATE")
    OrderMain selectByIdForUpdate(@Param("id") Long id);
}
