package com.quantaida.campus.module.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_repair_order")
public class RepairOrder {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String orderNo;
    private Long reporterId;
    private String reporterName;
    private String reporterPhone;
    private Long campusId;
    private String campusName;
    private String building;
    private String room;
    private String faultType;
    private String description;
    private String photos;
    private String expectTime;
    private String status;
    private Long workerId;
    private String workerName;
    private String dispatchRemark;
    private String reassignReason;
    private LocalDateTime dispatchTime;
    private LocalDateTime acceptTime;
    private LocalDateTime arriveTime;
    private String arrivePhotos;
    private String waitMaterialName;
    private LocalDateTime waitMaterialEta;
    private String waitMaterialPhotos;
    private LocalDateTime finishTime;
    private String finishPhotos;
    private BigDecimal workHours;
    private String materialsJson;
    private BigDecimal materialFee;
    private String acceptConclusion;
    private Integer returnCount;
    private String returnReason;
    private String returnPhotos;
    private Integer autoAccepted;
    private String cancelReason;
    private Long cancelledBy;
    private LocalDateTime responseDeadline;
    private Integer timeoutFlag;
    private Integer escalated;
    private LocalDateTime completedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
