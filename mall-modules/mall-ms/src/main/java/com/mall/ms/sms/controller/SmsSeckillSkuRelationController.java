package com.mall.ms.sms.controller;

import com.mall.common.core.utils.poi.ExcelUtil;
import com.mall.common.core.web.controller.BaseController;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.common.core.web.page.TableDataInfo;
import com.mall.common.log.annotation.Log;
import com.mall.common.log.enums.BusinessType;
import com.mall.common.security.annotation.RequiresPermissions;
import com.mall.ms.sms.domain.SmsSeckillSkuRelation;
import com.mall.ms.sms.service.ISmsSeckillSkuRelationService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 秒杀活动商品关联Controller
 * 
 * @author mall
 * @date 2026-12-02
 */
@RestController
@RequestMapping("/sms/seckillSkuRelation")
public class SmsSeckillSkuRelationController extends BaseController
{
    @Autowired
    private ISmsSeckillSkuRelationService smsSeckillSkuRelationService;

    /**
     * 查询秒杀活动商品关联列表
     */
    @RequiresPermissions("sms:seckillSkuRelation:list")
    @GetMapping("/list")
    public TableDataInfo list(SmsSeckillSkuRelation smsSeckillSkuRelation)
    {
        startPage();
        List<SmsSeckillSkuRelation> list = smsSeckillSkuRelationService.selectSmsSeckillSkuRelationList(smsSeckillSkuRelation);
        return getDataTable(list);
    }

    /**
     * 导出秒杀活动商品关联列表
     */
    @RequiresPermissions("sms:seckillSkuRelation:export")
    @Log(title = "秒杀活动商品关联", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, SmsSeckillSkuRelation smsSeckillSkuRelation)
    {
        List<SmsSeckillSkuRelation> list = smsSeckillSkuRelationService.selectSmsSeckillSkuRelationList(smsSeckillSkuRelation);
        ExcelUtil<SmsSeckillSkuRelation> util = new ExcelUtil<SmsSeckillSkuRelation>(SmsSeckillSkuRelation.class);
        util.exportExcel(response, list, "秒杀活动商品关联数据");
    }

    /**
     * 获取秒杀活动商品关联详细信息
     */
    @RequiresPermissions("sms:seckillSkuRelation:query")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        return success(smsSeckillSkuRelationService.selectSmsSeckillSkuRelationById(id));
    }

    /**
     * 新增秒杀活动商品关联
     */
    @RequiresPermissions("sms:seckillSkuRelation:add")
    @Log(title = "秒杀活动商品关联", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody SmsSeckillSkuRelation smsSeckillSkuRelation)
    {
        return toAjax(smsSeckillSkuRelationService.insertSmsSeckillSkuRelation(smsSeckillSkuRelation));
    }

    /**
     * 修改秒杀活动商品关联
     */
    @RequiresPermissions("sms:seckillSkuRelation:edit")
    @Log(title = "秒杀活动商品关联", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody SmsSeckillSkuRelation smsSeckillSkuRelation)
    {
        return toAjax(smsSeckillSkuRelationService.updateSmsSeckillSkuRelation(smsSeckillSkuRelation));
    }

    /**
     * 删除秒杀活动商品关联
     */
    @RequiresPermissions("sms:seckillSkuRelation:remove")
    @Log(title = "秒杀活动商品关联", businessType = BusinessType.DELETE)
	@DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        return toAjax(smsSeckillSkuRelationService.deleteSmsSeckillSkuRelationByIds(ids));
    }
}
