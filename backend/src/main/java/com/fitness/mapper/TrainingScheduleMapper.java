package com.fitness.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fitness.entity.TrainingSchedule;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface TrainingScheduleMapper extends BaseMapper<TrainingSchedule> {
}
