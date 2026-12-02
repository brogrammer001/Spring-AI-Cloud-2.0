package com.mall.ms.sms.controller;

import com.mall.common.core.utils.poi.ExcelUtil;
import com.mall.common.core.web.controller.BaseController;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.common.core.web.page.TableDataInfo;
import com.mall.common.log.annotation.Log;
import com.mall.common.log.enums.BusinessType;
import com.mall.common.security.annotation.RequiresPermissions;
import com.mall.ms.sms.domain.SmsSpuBounds;
import com.mall.ms.sms.service.ISmsSpuBoundsService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 商品spu积分设置Controller
 * 
 * @author mall
 * @date 2026-12-02
 */
@RestController
@RequestMapping("/sms/bounds")
public class SmsSpuBoundsController extends BaseController
{
    @Autowired
    private ISmsSpuBoundsService smsSpuBoundsService;

    /**
     * 查询商品spu积分设置列表
     */
    @RequiresPermissions("sms:bounds:list")
    @GetMapping("/list")
    public TableDataInfo list(SmsSpuBounds smsSpuBounds)
    {
        startPage();
        List<SmsSpuBounds> list = smsSpuBoundsService.selectSmsSpuBoundsList(smsSpuBounds);
        return getDataTable(list);
    }

    /**
     * 导出商品spu积分设置列表
     */
    @RequiresPermissions("sms:bounds:export")
    @Log(title = "商品spu积分设置", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, SmsSpuBounds smsSpuBounds)
    {
        List<SmsSpuBounds> list = smsSpuBoundsService.selectSmsSpuBoundsList(smsSpuBounds);
        ExcelUtil<SmsSpuBounds> util = new ExcelUtil<SmsSpuBounds>(SmsSpuBounds.class);
        util.exportExcel(response, list, "商品spu积分设置数据");
    }

    /**
     * 获取商品spu积分设置详细信息
     */
    @RequiresPermissions("sms:bounds:query")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        return success(smsSpuBoundsService.selectSmsSpuBoundsById(id));
    }

    /**
     * 新增商品spu积分设置
     */
    @RequiresPermissions("sms:bounds:add")
    @Log(title = "商品spu积分设置", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody SmsSpuBounds smsSpuBounds)
    {
        return toAjax(smsSpuBoundsService.insertSmsSpuBounds(smsSpuBounds));
    }

    /**
     * 修改商品spu积分设置
     */
    @RequiresPermissions("sms:bounds:edit")
    @Log(title = "商品spu积分设置", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody SmsSpuBounds smsSpuBounds)
    {
        return toAjax(smsSpuBoundsService.updateSmsSpuBounds(smsSpuBounds));
    }

    /**
     * 删除商品spu积分设置
     */
    @RequiresPermissions("sms:bounds:remove")
    @Log(title = "商品spu积分设置", businessType = BusinessType.DELETE)
	@DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        return toAjax(smsSpuBoundsService.deleteSmsSpuBoundsByIds(ids));
    }
}
