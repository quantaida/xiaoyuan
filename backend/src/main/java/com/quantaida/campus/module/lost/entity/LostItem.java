package com.quantaida.campus.module.lost.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_lost_item")
public class LostItem {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String itemType;
    private String itemName;
    private String category;
    private String lostTime;
    private String location;
    private String description;
    private String photos;
    private Integer contactPublic;
    private String contactPhone;
    private Long publisherId;
    private String publisherName;
    private String status;
    private String rejectReason;
    private Long claimBy;
    private String claimName;
    private LocalDateTime claimTime;
    private String closeReason;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
