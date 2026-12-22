package com.fitness.mapper;

import com.fitness.entity.TrainingRecord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

@Mapper
public interface TrainingRecordMapper extends BaseMapper<TrainingRecord> {

    List<TrainingRecord> selectByPlanId(@Param("planId") Long planId, @Param("userId") Long userId);

    List<TrainingRecord> selectByDateRange(@Param("userId") Long userId,
                                           @Param("startDate") Date startDate,
                                           @Param("endDate") Date endDate);

    List<TrainingRecord> selectAllByUser(@Param("userId") Long userId);

    int countByDate(@Param("userId") Long userId, @Param("date") Date date);
}