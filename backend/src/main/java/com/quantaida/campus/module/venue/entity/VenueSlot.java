package com.quantaida.campus.module.venue.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("biz_venue_slot")
public class VenueSlot {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long venueId;
    private LocalDate slotDate;
    private String slotNo;
    private String startTime;
    private String endTime;
    private BigDecimal price;
    private BigDecimal deposit;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
