package com.mall.ms.sms.mapper;

import com.mall.ms.sms.domain.SmsSkuFullReduction;

import java.util.List;

/**
 * 商品满减信息Mapper接口
 * 
 * @author mall
 * @date 2026-12-02
 */
public interface SmsSkuFullReductionMapper 
{
    /**
     * 查询商品满减信息
     * 
     * @param id 商品满减信息主键
     * @return 商品满减信息
     */
    public SmsSkuFullReduction selectSmsSkuFullReductionById(Long id);

    /**
     * 查询商品满减信息列表
     * 
     * @param smsSkuFullReduction 商品满减信息
     * @return 商品满减信息集合
     */
    public List<SmsSkuFullReduction> selectSmsSkuFullReductionList(SmsSkuFullReduction smsSkuFullReduction);

    /**
     * 新增商品满减信息
     * 
     * @param smsSkuFullReduction 商品满减信息
     * @return 结果
     */
    public int insertSmsSkuFullReduction(SmsSkuFullReduction smsSkuFullReduction);

    /**
     * 修改商品满减信息
     * 
     * @param smsSkuFullReduction 商品满减信息
     * @return 结果
     */
    public int updateSmsSkuFullReduction(SmsSkuFullReduction smsSkuFullReduction);

    /**
     * 删除商品满减信息
     * 
     * @param id 商品满减信息主键
     * @return 结果
     */
    public int deleteSmsSkuFullReductionById(Long id);

    /**
     * 批量删除商品满减信息
     * 
     * @param ids 需要删除的数据主键集合
     * @return 结果
     */
    public int deleteSmsSkuFullReductionByIds(Long[] ids);
}
