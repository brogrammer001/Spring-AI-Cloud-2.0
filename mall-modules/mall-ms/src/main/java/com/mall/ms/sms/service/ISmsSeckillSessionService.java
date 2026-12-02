package com.mall.ms.sms.service;

import com.mall.ms.sms.domain.SmsSeckillSession;

import java.util.List;

/**
 * 秒杀活动场次Service接口
 * 
 * @author mall
 * @date 2026-12-02
 */
public interface ISmsSeckillSessionService 
{
    /**
     * 查询秒杀活动场次
     * 
     * @param id 秒杀活动场次主键
     * @return 秒杀活动场次
     */
    public SmsSeckillSession selectSmsSeckillSessionById(Long id);

    /**
     * 查询秒杀活动场次列表
     * 
     * @param smsSeckillSession 秒杀活动场次
     * @return 秒杀活动场次集合
     */
    public List<SmsSeckillSession> selectSmsSeckillSessionList(SmsSeckillSession smsSeckillSession);

    /**
     * 新增秒杀活动场次
     * 
     * @param smsSeckillSession 秒杀活动场次
     * @return 结果
     */
    public int insertSmsSeckillSession(SmsSeckillSession smsSeckillSession);

    /**
     * 修改秒杀活动场次
     * 
     * @param smsSeckillSession 秒杀活动场次
     * @return 结果
     */
    public int updateSmsSeckillSession(SmsSeckillSession smsSeckillSession);

    /**
     * 批量删除秒杀活动场次
     * 
     * @param ids 需要删除的秒杀活动场次主键集合
     * @return 结果
     */
    public int deleteSmsSeckillSessionByIds(Long[] ids);

    /**
     * 删除秒杀活动场次信息
     * 
     * @param id 秒杀活动场次主键
     * @return 结果
     */
    public int deleteSmsSeckillSessionById(Long id);
}
