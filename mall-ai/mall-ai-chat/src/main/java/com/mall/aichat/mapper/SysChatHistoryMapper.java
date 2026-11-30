package com.mall.aichat.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mall.aichat.domain.SysChatHistory;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 【请填写功能名称】Mapper接口
 * 
 * @author mall
 * @date 2026-07-04
 */
public interface SysChatHistoryMapper extends BaseMapper<SysChatHistory>
{
    /**
     * 查询【请填写功能名称】
     * 
     * @param conversationId 【请填写功能名称】主键
     * @return 【请填写功能名称】
     */
    public List<SysChatHistory> selectSysChatHistoryByConversationId(String conversationId);

    public SysChatHistory selectSysChatHistoryById(String id);

    /**
     * 查询【请填写功能名称】列表
     * 
     * @param sysChatHistory 【请填写功能名称】
     * @return 【请填写功能名称】集合
     */
    public List<SysChatHistory> selectSysChatHistoryList(SysChatHistory sysChatHistory);

    /**
     * 新增【请填写功能名称】
     * 
     * @param sysChatHistory 【请填写功能名称】
     * @return 结果
     */
    public int insertSysChatHistory(SysChatHistory sysChatHistory);

    /**
     * 修改【请填写功能名称】
     * 
     * @param sysChatHistory 【请填写功能名称】
     * @return 结果
     */
    public int updateSysChatHistory(SysChatHistory sysChatHistory);

    /**
     * 删除【请填写功能名称】
     * 
     * @param conversationId 【请填写功能名称】主键
     * @return 结果
     */
    public int deleteSysChatHistoryByConversationId(String conversationId);

    public int deleteSysChatHistoryById(String id);

    /**
     * 批量删除【请填写功能名称】
     * 
     * @param conversationIds 需要删除的数据主键集合
     * @return 结果
     */
    public int deleteSysChatHistoryByConversationIds(String[] conversationIds);


    List<SysChatHistory> selectSysChatHistoryListAll(SysChatHistory sysChatHistory);

    /**
     * 按“会话 + 轮次ID + 消息类型”统计，用于落库幂等判断
     */
    int countByMessage(@Param("conversationId") String conversationId,
                       @Param("messageId") String messageId,
                       @Param("type") String type);

    /**
     * 按“会话 + 轮次ID + 消息类型”更新状态（仅 PENDING 会生效，天然幂等）
     */
    int updateStatusByMessage(@Param("conversationId") String conversationId,
                              @Param("messageId") String messageId,
                              @Param("type") String type,
                              @Param("status") String status,
                              @Param("errorMsg") String errorMsg);
}
