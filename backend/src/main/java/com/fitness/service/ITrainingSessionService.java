package com.fitness.service;

import com.fitness.dto.FinishSessionDTO;
import com.fitness.dto.Result;
import com.fitness.dto.SetSaveDTO;
import com.fitness.dto.StartSessionDTO;
import java.util.Map;

/**
 * 训练会话服务（阶段2）
 */
public interface ITrainingSessionService {
    Result<Object> startSession(Long userId, StartSessionDTO dto);

    Result<Object> getSessionDetail(Long userId, Long id);

    Result<Object> listSessions(Long userId, String startDate, String endDate, Integer status);

    Result<Object> getActiveSession(Long userId);

    Result<Object> saveSet(Long userId, Long sessionId, SetSaveDTO dto);

    Result<Object> deleteSet(Long userId, Long sessionId, Long setId);

    Result<Object> pauseSession(Long userId, Long id);

    Result<Object> resumeSession(Long userId, Long id);

    Result<Object> finishSession(Long userId, Long id, FinishSessionDTO dto);

    Result<Object> interruptSession(Long userId, Long id, FinishSessionDTO dto);

    Result<Object> skipSet(Long userId, Long sessionId, Long setId);

    Result<Object> abandonSet(Long userId, Long sessionId, Long setId);

    Result<Object> correctSet(Long userId, Long sessionId, Long setId, Map<String, Object> body);

    Result<Object> replaceCandidates(Long userId, Long sessionId, Long sessionActionId);

    Result<Object> replaceAction(Long userId, Long sessionId, Long sessionActionId, Long newActionId);
}
