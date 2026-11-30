package com.mall.aichat.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.mall.aichat.domain.AiAgentToolCallLog;
import com.mall.aichat.domain.SysChatHistory;
import com.mall.aichat.mapper.SysChatHistoryMapper;
import com.mall.aichat.service.IAiAgentToolCallLogService;
import com.mall.aichat.service.ISysChatHistoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

/**
 * 【请填写功能名称】Service业务层处理
 * 
 * @author mall
 * @date 2026-07-04
 */
@Service
public class SysChatHistoryServiceImpl extends ServiceImpl<SysChatHistoryMapper, SysChatHistory> implements ISysChatHistoryService
{
    @Autowired
    private SysChatHistoryMapper sysChatHistoryMapper;

    @Autowired
    private IAiAgentToolCallLogService aiAgentToolCallLogService;

    /**
     * 查询【请填写功能名称】
     * 
     * @param conversationId 【请填写功能名称】主键
     * @return 【请填写功能名称】
     */
    @Override
    public List<SysChatHistory> selectSysChatHistoryByConversationId(String conversationId)
    {
        List<SysChatHistory> historyList = sysChatHistoryMapper.selectSysChatHistoryByConversationId(conversationId);
        if (historyList == null || historyList.isEmpty()) {
            return historyList;
        }
        AiAgentToolCallLog query = new AiAgentToolCallLog();
        query.setConversationId(conversationId);
        attachToolCallLogs(historyList, aiAgentToolCallLogService.selectAiAgentToolCallLogList(query));
        return historyList;
    }

    /**
     * 将工具调用日志按轮次聚合：每条日志归入"时间上最近一次用户提问"所在的轮次，
     * 挂到该轮最终助手回复的 toolCallLogs 字段上，供前端在回答下展示完整执行过程
     *
     * @param historyList 会话历史（按 sequence_id 升序）
     * @param toolCallLogs 该会话下的工具调用日志
     */
    private void attachToolCallLogs(List<SysChatHistory> historyList, List<AiAgentToolCallLog> toolCallLogs) {
        if (toolCallLogs == null || toolCallLogs.isEmpty()) {
            return;
        }
        List<AiAgentToolCallLog> sortedLogs = new ArrayList<>(toolCallLogs);
        sortedLogs.sort(Comparator.comparing(AiAgentToolCallLog::getCreateTime,
            Comparator.nullsLast(Date::compareTo)));

        // 按用户提问切分轮次，记录每轮的提问消息与最终助手回复
        List<SysChatHistory> turnQuestions = new ArrayList<>();
        List<SysChatHistory> turnFinalAnswers = new ArrayList<>();
        SysChatHistory lastAssistant = null;
        for (SysChatHistory history : historyList) {
            if ("user".equalsIgnoreCase(history.getType())) {
                turnQuestions.add(history);
                turnFinalAnswers.add(null);
                lastAssistant = null;
            } else if ("assistant".equalsIgnoreCase(history.getType())) {
                lastAssistant = history;
                if (!turnFinalAnswers.isEmpty()) {
                    turnFinalAnswers.set(turnFinalAnswers.size() - 1, history);
                }
            }
        }
        if (turnQuestions.isEmpty()) {
            // 无用户提问的异常会话：全部挂到最后一条助手消息，避免明细丢失
            if (lastAssistant != null) {
                lastAssistant.setToolCallLogs(new ArrayList<>(sortedLogs));
            }
            return;
        }

        int turnIndex = 0;
        for (AiAgentToolCallLog log : sortedLogs) {
            // 前进到"时间上最近一次提问"所在的轮次
            while (turnIndex + 1 < turnQuestions.size()
                && log.getCreateTime() != null
                && !isAfter(turnQuestions.get(turnIndex + 1).getTimestamp(), log.getCreateTime())) {
                turnIndex++;
            }
            // 该轮无助手回复（会话中断等）时挂到提问消息上，避免明细丢失
            SysChatHistory target = turnFinalAnswers.get(turnIndex) != null
                ? turnFinalAnswers.get(turnIndex)
                : turnQuestions.get(turnIndex);
            if (target.getToolCallLogs() == null) {
                target.setToolCallLogs(new ArrayList<>());
            }
            target.getToolCallLogs().add(log);
        }
    }

    private boolean isAfter(Date time, Date reference) {
        return time != null && reference != null && time.after(reference);
    }

    @Override
    public SysChatHistory selectSysChatHistoryById(String id) {
        return sysChatHistoryMapper.selectSysChatHistoryById(id);
    }

    /**
     * 查询【请填写功能名称】列表
     * 
     * @param sysChatHistory 【请填写功能名称】
     * @return 【请填写功能名称】
     */
    @Override
    public List<SysChatHistory> selectSysChatHistoryList(SysChatHistory sysChatHistory)
    {
        return sysChatHistoryMapper.selectSysChatHistoryList(sysChatHistory);
    }

    /**
     * 新增【请填写功能名称】
     * 
     * @param sysChatHistory 【请填写功能名称】
     * @return 结果
     */
    @Override
    public int insertSysChatHistory(SysChatHistory sysChatHistory)
    {
        return sysChatHistoryMapper.insertSysChatHistory(sysChatHistory);
    }

    /**
     * 修改【请填写功能名称】
     * 
     * @param sysChatHistory 【请填写功能名称】
     * @return 结果
     */
    @Override
    public int updateSysChatHistory(SysChatHistory sysChatHistory)
    {
        return sysChatHistoryMapper.updateSysChatHistory(sysChatHistory);
    }

    @Override
    public boolean existsByMessage(String conversationId, String messageId, String type)
    {
        if (conversationId == null || messageId == null || type == null) {
            return false;
        }
        return sysChatHistoryMapper.countByMessage(conversationId, messageId, type) > 0;
    }

    @Override
    public int updateStatusByMessage(String conversationId, String messageId, String type, String status, String errorMsg)
    {
        if (conversationId == null || messageId == null || type == null || status == null) {
            return 0;
        }
        return sysChatHistoryMapper.updateStatusByMessage(conversationId, messageId, type, status, errorMsg);
    }

    /**
     * 批量删除【请填写功能名称】
     * 
     * @param conversationIds 需要删除的【请填写功能名称】主键
     * @return 结果
     */
    @Override
    public int deleteSysChatHistoryByConversationIds(String[] conversationIds)
    {
        return sysChatHistoryMapper.deleteSysChatHistoryByConversationIds(conversationIds);
    }

    /**
     * 删除【请填写功能名称】信息
     * 
     * @param conversationId 【请填写功能名称】主键
     * @return 结果
     */
    @Override
    public int deleteSysChatHistoryByConversationId(String conversationId)
    {
        return sysChatHistoryMapper.deleteSysChatHistoryByConversationId(conversationId);
    }

    @Override
    public int deleteSysChatHistoryById(String id) {
        return sysChatHistoryMapper.deleteSysChatHistoryById(id);
    }

    @Override
    public List<SysChatHistory> selectSysChatHistoryListAll(SysChatHistory sysChatHistory) {
        return sysChatHistoryMapper.selectSysChatHistoryListAll(sysChatHistory);
    }
}
