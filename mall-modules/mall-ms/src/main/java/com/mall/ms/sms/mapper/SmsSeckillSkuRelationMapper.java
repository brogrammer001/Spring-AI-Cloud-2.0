package com.mall.ms.sms.mapper;

import com.mall.ms.sms.domain.SmsSeckillSkuRelation;

import java.util.List;

/**
 * 秒杀活动商品关联Mapper接口
 * 
 * @author mall
 * @date 2026-12-02
 */
public interface SmsSeckillSkuRelationMapper 
{
    /**
     * 查询秒杀活动商品关联
     * 
     * @param id 秒杀活动商品关联主键
     * @return 秒杀活动商品关联
     */
    public SmsSeckillSkuRelation selectSmsSeckillSkuRelationById(Long id);

    /**
     * 查询秒杀活动商品关联列表
     * 
     * @param smsSeckillSkuRelation 秒杀活动商品关联
     * @return 秒杀活动商品关联集合
     */
    public List<SmsSeckillSkuRelation> selectSmsSeckillSkuRelationList(SmsSeckillSkuRelation smsSeckillSkuRelation);

    /**
     * 新增秒杀活动商品关联
     * 
     * @param smsSeckillSkuRelation 秒杀活动商品关联
     * @return 结果
     */
    public int insertSmsSeckillSkuRelation(SmsSeckillSkuRelation smsSeckillSkuRelation);

    /**
     * 修改秒杀活动商品关联
     * 
     * @param smsSeckillSkuRelation 秒杀活动商品关联
     * @return 结果
     */
    public int updateSmsSeckillSkuRelation(SmsSeckillSkuRelation smsSeckillSkuRelation);

    /**
     * 删除秒杀活动商品关联
     * 
     * @param id 秒杀活动商品关联主键
     * @return 结果
     */
    public int deleteSmsSeckillSkuRelationById(Long id);

    /**
     * 批量删除秒杀活动商品关联
     * 
     * @param ids 需要删除的数据主键集合
     * @return 结果
     */
    public int deleteSmsSeckillSkuRelationByIds(Long[] ids);
}
