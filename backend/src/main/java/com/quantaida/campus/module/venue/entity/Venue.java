package com.quantaida.campus.module.venue.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_venue")
public class Venue {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String venueName;
    private Long campusId;
    private String campusName;
    private String venueType;
    private Integer capacity;
    private BigDecimal basePrice;
    private BigDecimal deposit;
    private Integer internalAdvanceDays;
    private Integer externalAdvanceDays;
    private String coverImage;
    private String openTime;
    private String closeTime;
    private String description;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
