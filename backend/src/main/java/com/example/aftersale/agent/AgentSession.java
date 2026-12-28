package com.example.aftersale.agent;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("agent_session")
public class AgentSession {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long orderId;
    private Long userId;
    private String summaryOrderNo;
    private String summaryAfterSaleTypes;
    private String summaryOpenQuestions;
    private Integer compressedUpToSeq;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getOrderId() { return orderId; }
    public void setOrderId(Long orderId) { this.orderId = orderId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getSummaryOrderNo() { return summaryOrderNo; }
    public void setSummaryOrderNo(String summaryOrderNo) { this.summaryOrderNo = summaryOrderNo; }
    public String getSummaryAfterSaleTypes() { return summaryAfterSaleTypes; }
    public void setSummaryAfterSaleTypes(String summaryAfterSaleTypes) { this.summaryAfterSaleTypes = summaryAfterSaleTypes; }
    public String getSummaryOpenQuestions() { return summaryOpenQuestions; }
    public void setSummaryOpenQuestions(String summaryOpenQuestions) { this.summaryOpenQuestions = summaryOpenQuestions; }
    public Integer getCompressedUpToSeq() { return compressedUpToSeq; }
    public void setCompressedUpToSeq(Integer compressedUpToSeq) { this.compressedUpToSeq = compressedUpToSeq; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
