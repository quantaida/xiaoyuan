package com.quantaida.campus.module.venue.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("biz_venue_booking")
public class VenueBooking {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String bookingNo;
    private Long venueId;
    private String venueName;
    private Long slotId;
    private LocalDate slotDate;
    private String slotNo;
    private String startTime;
    private String endTime;
    private Long userId;
    private String userName;
    private String userPhone;
    private String userType;
    private String purpose;
    private Integer persons;
    private String status;
    private String verifyCode;
    private BigDecimal fee;
    private BigDecimal deposit;
    private Integer paid;
    private String reviewReason;
    private String appealReason;
    private String cancelReason;
    private LocalDateTime checkinTime;
    private LocalDateTime leaveTime;
    private BigDecimal overtimeFee;
    private Integer overtimeMinutes;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
