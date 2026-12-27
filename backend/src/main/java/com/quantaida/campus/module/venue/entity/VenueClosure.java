package com.quantaida.campus.module.venue.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("biz_venue_closure")
public class VenueClosure {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long venueId;
    private String venueName;
    private LocalDate startDate;
    private LocalDate endDate;
    private String reason;
    private Integer affectedCount;
    private Long createdBy;
    private LocalDateTime createdAt;
}
