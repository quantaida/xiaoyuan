package com.quantaida.campus.module.repair.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.quantaida.campus.module.repair.entity.RepairOrder;
import org.apache.ibatis.annotations.Param;

public interface RepairOrderMapper extends BaseMapper<RepairOrder> {
    long countOpenByWorker(@Param("workerId") Long workerId);
}
