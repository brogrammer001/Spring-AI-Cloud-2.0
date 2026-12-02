package com.mall.ms.sms.controller;

import com.mall.common.core.utils.poi.ExcelUtil;
import com.mall.common.core.web.controller.BaseController;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.common.core.web.page.TableDataInfo;
import com.mall.common.log.annotation.Log;
import com.mall.common.log.enums.BusinessType;
import com.mall.common.security.annotation.RequiresPermissions;
import com.mall.ms.sms.domain.SmsSeckillPromotion;
import com.mall.ms.sms.service.ISmsSeckillPromotionService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 秒杀活动Controller
 * 
 * @author mall
 * @date 2026-12-02
 */
@RestController
@RequestMapping("/sms/promotion")
public class SmsSeckillPromotionController extends BaseController
{
    @Autowired
    private ISmsSeckillPromotionService smsSeckillPromotionService;

    /**
     * 查询秒杀活动列表
     */
    @RequiresPermissions("sms:promotion:list")
    @GetMapping("/list")
    public TableDataInfo list(SmsSeckillPromotion smsSeckillPromotion)
    {
        startPage();
        List<SmsSeckillPromotion> list = smsSeckillPromotionService.selectSmsSeckillPromotionList(smsSeckillPromotion);
        return getDataTable(list);
    }

    /**
     * 导出秒杀活动列表
     */
    @RequiresPermissions("sms:promotion:export")
    @Log(title = "秒杀活动", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, SmsSeckillPromotion smsSeckillPromotion)
    {
        List<SmsSeckillPromotion> list = smsSeckillPromotionService.selectSmsSeckillPromotionList(smsSeckillPromotion);
        ExcelUtil<SmsSeckillPromotion> util = new ExcelUtil<SmsSeckillPromotion>(SmsSeckillPromotion.class);
        util.exportExcel(response, list, "秒杀活动数据");
    }

    /**
     * 获取秒杀活动详细信息
     */
    @RequiresPermissions("sms:promotion:query")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        return success(smsSeckillPromotionService.selectSmsSeckillPromotionById(id));
    }

    /**
     * 新增秒杀活动
     */
    @RequiresPermissions("sms:promotion:add")
    @Log(title = "秒杀活动", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody SmsSeckillPromotion smsSeckillPromotion)
    {
        return toAjax(smsSeckillPromotionService.insertSmsSeckillPromotion(smsSeckillPromotion));
    }

    /**
     * 修改秒杀活动
     */
    @RequiresPermissions("sms:promotion:edit")
    @Log(title = "秒杀活动", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody SmsSeckillPromotion smsSeckillPromotion)
    {
        return toAjax(smsSeckillPromotionService.updateSmsSeckillPromotion(smsSeckillPromotion));
    }

    /**
     * 删除秒杀活动
     */
    @RequiresPermissions("sms:promotion:remove")
    @Log(title = "秒杀活动", businessType = BusinessType.DELETE)
	@DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        return toAjax(smsSeckillPromotionService.deleteSmsSeckillPromotionByIds(ids));
    }
}
