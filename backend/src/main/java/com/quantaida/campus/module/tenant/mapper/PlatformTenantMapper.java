package com.quantaida.campus.module.tenant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.quantaida.campus.module.tenant.entity.PlatformTenant;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface PlatformTenantMapper extends BaseMapper<PlatformTenant> {
    List<PlatformTenant> selectEnabledForLogin(@Param("keyword") String keyword, @Param("offset") int offset, @Param("limit") int limit);

    long countEnabledForLogin(@Param("keyword") String keyword);
}
