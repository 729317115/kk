package com.travel.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.travel.persistence.entity.PlanningTaskEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PlanningTaskMapper extends BaseMapper<PlanningTaskEntity> {
}
