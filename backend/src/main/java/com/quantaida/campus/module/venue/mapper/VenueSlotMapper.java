package com.quantaida.campus.module.venue.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.quantaida.campus.module.venue.entity.VenueSlot;
import org.apache.ibatis.annotations.Param;

public interface VenueSlotMapper extends BaseMapper<VenueSlot> {
    int occupySlot(@Param("slotId") Long slotId);

    int releaseSlot(@Param("slotId") Long slotId);
}
