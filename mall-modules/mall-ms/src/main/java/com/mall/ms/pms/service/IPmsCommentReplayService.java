package com.mall.ms.pms.service;

import com.mall.ms.pms.domain.PmsCommentReplay;

import java.util.List;

/**
 * 商品评价回复关系Service接口
 * 
 * @author mall
 * @date 2026-12-02
 */
public interface IPmsCommentReplayService 
{
    /**
     * 查询商品评价回复关系
     * 
     * @param id 商品评价回复关系主键
     * @return 商品评价回复关系
     */
    public PmsCommentReplay selectPmsCommentReplayById(Long id);

    /**
     * 查询商品评价回复关系列表
     * 
     * @param pmsCommentReplay 商品评价回复关系
     * @return 商品评价回复关系集合
     */
    public List<PmsCommentReplay> selectPmsCommentReplayList(PmsCommentReplay pmsCommentReplay);

    /**
     * 新增商品评价回复关系
     * 
     * @param pmsCommentReplay 商品评价回复关系
     * @return 结果
     */
    public int insertPmsCommentReplay(PmsCommentReplay pmsCommentReplay);

    /**
     * 修改商品评价回复关系
     * 
     * @param pmsCommentReplay 商品评价回复关系
     * @return 结果
     */
    public int updatePmsCommentReplay(PmsCommentReplay pmsCommentReplay);

    /**
     * 批量删除商品评价回复关系
     * 
     * @param ids 需要删除的商品评价回复关系主键集合
     * @return 结果
     */
    public int deletePmsCommentReplayByIds(Long[] ids);

    /**
     * 删除商品评价回复关系信息
     * 
     * @param id 商品评价回复关系主键
     * @return 结果
     */
    public int deletePmsCommentReplayById(Long id);
}
