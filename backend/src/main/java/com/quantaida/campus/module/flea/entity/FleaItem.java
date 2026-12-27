package com.quantaida.campus.module.flea.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_flea_item")
public class FleaItem {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String title;
    private String category;
    private String conditionLevel;
    private BigDecimal price;
    private BigDecimal originalPrice;
    private String images;
    private String campusName;
    private String tradeLocation;
    private String description;
    private Integer contactPublic;
    private String contactPhone;
    private Long publisherId;
    private String publisherName;
    private String status;
    private String rejectReason;
    private String offReason;
    private Integer violationCount;
    private Integer viewCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
