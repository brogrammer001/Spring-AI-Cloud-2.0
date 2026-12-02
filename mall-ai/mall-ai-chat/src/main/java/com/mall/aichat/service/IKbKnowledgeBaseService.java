package com.mall.aichat.service;

import com.mall.aichat.domain.KbKnowledgeBase;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 知识库Service接口
 * 
 * @author mall
 * @date 2026-07-05
 */
public interface IKbKnowledgeBaseService 
{
    /**
     * 查询知识库
     * 
     * @param id 知识库主键
     * @return 知识库
     */
    public KbKnowledgeBase selectKbKnowledgeBaseById(String id);

    /**
     * 查询知识库列表
     * 
     * @param kbKnowledgeBase 知识库
     * @return 知识库集合
     */
    public List<KbKnowledgeBase> selectKbKnowledgeBaseList(KbKnowledgeBase kbKnowledgeBase);

    /**
     * 批量查询知识库名称
     *
     * @param ids 知识库主键集合
     * @return 知识库ID -> 名称
     */
    public Map<String, String> selectNameMapByIds(Collection<String> ids);

    /**
     * 新增知识库
     * 
     * @param kbKnowledgeBase 知识库
     * @return 结果
     */
    public int insertKbKnowledgeBase(KbKnowledgeBase kbKnowledgeBase);

    /**
     * 修改知识库
     * 
     * @param kbKnowledgeBase 知识库
     * @return 结果
     */
    public int updateKbKnowledgeBase(KbKnowledgeBase kbKnowledgeBase);

    /**
     * 批量删除知识库
     * 
     * @param ids 需要删除的知识库主键集合
     * @return 结果
     */
    public int deleteKbKnowledgeBaseByIds(String[] ids);

    /**
     * 删除知识库信息
     * 
     * @param id 知识库主键
     * @return 结果
     */
    public int deleteKbKnowledgeBaseById(String id);
}
