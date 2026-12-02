package com.mall.ms.pms.service.impl;

import com.mall.ms.pms.domain.PmsProductAttrValue;
import com.mall.ms.pms.mapper.PmsProductAttrValueMapper;
import com.mall.ms.pms.service.IPmsProductAttrValueService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * spu属性值Service业务层处理
 * 
 * @author mall
 * @date 2026-12-02
 */
@Service
public class PmsProductAttrValueServiceImpl implements IPmsProductAttrValueService 
{
    @Autowired
    private PmsProductAttrValueMapper pmsProductAttrValueMapper;

    /**
     * 查询spu属性值
     * 
     * @param id spu属性值主键
     * @return spu属性值
     */
    @Override
    public PmsProductAttrValue selectPmsProductAttrValueById(Long id)
    {
        return pmsProductAttrValueMapper.selectPmsProductAttrValueById(id);
    }

    /**
     * 查询spu属性值列表
     * 
     * @param pmsProductAttrValue spu属性值
     * @return spu属性值
     */
    @Override
    public List<PmsProductAttrValue> selectPmsProductAttrValueList(PmsProductAttrValue pmsProductAttrValue)
    {
        return pmsProductAttrValueMapper.selectPmsProductAttrValueList(pmsProductAttrValue);
    }

    /**
     * 新增spu属性值
     * 
     * @param pmsProductAttrValue spu属性值
     * @return 结果
     */
    @Override
    public int insertPmsProductAttrValue(PmsProductAttrValue pmsProductAttrValue)
    {
        return pmsProductAttrValueMapper.insertPmsProductAttrValue(pmsProductAttrValue);
    }

    /**
     * 修改spu属性值
     * 
     * @param pmsProductAttrValue spu属性值
     * @return 结果
     */
    @Override
    public int updatePmsProductAttrValue(PmsProductAttrValue pmsProductAttrValue)
    {
        return pmsProductAttrValueMapper.updatePmsProductAttrValue(pmsProductAttrValue);
    }

    /**
     * 批量删除spu属性值
     * 
     * @param ids 需要删除的spu属性值主键
     * @return 结果
     */
    @Override
    public int deletePmsProductAttrValueByIds(Long[] ids)
    {
        return pmsProductAttrValueMapper.deletePmsProductAttrValueByIds(ids);
    }

    /**
     * 删除spu属性值信息
     * 
     * @param id spu属性值主键
     * @return 结果
     */
    @Override
    public int deletePmsProductAttrValueById(Long id)
    {
        return pmsProductAttrValueMapper.deletePmsProductAttrValueById(id);
    }
}
