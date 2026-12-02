package com.mall.ms.sms.service.impl;

import com.mall.ms.sms.domain.SmsMemberPrice;
import com.mall.ms.sms.mapper.SmsMemberPriceMapper;
import com.mall.ms.sms.service.ISmsMemberPriceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 商品会员价格Service业务层处理
 * 
 * @author mall
 * @date 2026-12-02
 */
@Service
public class SmsMemberPriceServiceImpl implements ISmsMemberPriceService 
{
    @Autowired
    private SmsMemberPriceMapper smsMemberPriceMapper;

    /**
     * 查询商品会员价格
     * 
     * @param id 商品会员价格主键
     * @return 商品会员价格
     */
    @Override
    public SmsMemberPrice selectSmsMemberPriceById(Long id)
    {
        return smsMemberPriceMapper.selectSmsMemberPriceById(id);
    }

    /**
     * 查询商品会员价格列表
     * 
     * @param smsMemberPrice 商品会员价格
     * @return 商品会员价格
     */
    @Override
    public List<SmsMemberPrice> selectSmsMemberPriceList(SmsMemberPrice smsMemberPrice)
    {
        return smsMemberPriceMapper.selectSmsMemberPriceList(smsMemberPrice);
    }

    /**
     * 新增商品会员价格
     * 
     * @param smsMemberPrice 商品会员价格
     * @return 结果
     */
    @Override
    public int insertSmsMemberPrice(SmsMemberPrice smsMemberPrice)
    {
        return smsMemberPriceMapper.insertSmsMemberPrice(smsMemberPrice);
    }

    /**
     * 修改商品会员价格
     * 
     * @param smsMemberPrice 商品会员价格
     * @return 结果
     */
    @Override
    public int updateSmsMemberPrice(SmsMemberPrice smsMemberPrice)
    {
        return smsMemberPriceMapper.updateSmsMemberPrice(smsMemberPrice);
    }

    /**
     * 批量删除商品会员价格
     * 
     * @param ids 需要删除的商品会员价格主键
     * @return 结果
     */
    @Override
    public int deleteSmsMemberPriceByIds(Long[] ids)
    {
        return smsMemberPriceMapper.deleteSmsMemberPriceByIds(ids);
    }

    /**
     * 删除商品会员价格信息
     * 
     * @param id 商品会员价格主键
     * @return 结果
     */
    @Override
    public int deleteSmsMemberPriceById(Long id)
    {
        return smsMemberPriceMapper.deleteSmsMemberPriceById(id);
    }
}
