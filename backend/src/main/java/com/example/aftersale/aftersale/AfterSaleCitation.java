package com.example.aftersale.aftersale;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("after_sale_citation")
public class AfterSaleCitation {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long afterSaleId;
    private Long segmentId;
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getAfterSaleId() { return afterSaleId; }
    public void setAfterSaleId(Long afterSaleId) { this.afterSaleId = afterSaleId; }
    public Long getSegmentId() { return segmentId; }
    public void setSegmentId(Long segmentId) { this.segmentId = segmentId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
