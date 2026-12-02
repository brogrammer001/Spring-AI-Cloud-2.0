package com.mall.ms.wms.controller;

import com.mall.common.core.utils.poi.ExcelUtil;
import com.mall.common.core.web.controller.BaseController;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.common.core.web.page.TableDataInfo;
import com.mall.common.log.annotation.Log;
import com.mall.common.log.enums.BusinessType;
import com.mall.common.security.annotation.RequiresPermissions;
import com.mall.ms.wms.domain.WmsWareOrderTaskDetail;
import com.mall.ms.wms.service.IWmsWareOrderTaskDetailService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 库存工作单Controller
 * 
 * @author mall
 * @date 2026-12-02
 */
@RestController
@RequestMapping("/wms/taskDetail")
public class WmsWareOrderTaskDetailController extends BaseController
{
    @Autowired
    private IWmsWareOrderTaskDetailService wmsWareOrderTaskDetailService;

    /**
     * 查询库存工作单列表
     */
    @RequiresPermissions("wms:taskDetail:list")
    @GetMapping("/list")
    public TableDataInfo list(WmsWareOrderTaskDetail wmsWareOrderTaskDetail)
    {
        startPage();
        List<WmsWareOrderTaskDetail> list = wmsWareOrderTaskDetailService.selectWmsWareOrderTaskDetailList(wmsWareOrderTaskDetail);
        return getDataTable(list);
    }

    /**
     * 导出库存工作单列表
     */
    @RequiresPermissions("wms:taskDetail:export")
    @Log(title = "库存工作单", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, WmsWareOrderTaskDetail wmsWareOrderTaskDetail)
    {
        List<WmsWareOrderTaskDetail> list = wmsWareOrderTaskDetailService.selectWmsWareOrderTaskDetailList(wmsWareOrderTaskDetail);
        ExcelUtil<WmsWareOrderTaskDetail> util = new ExcelUtil<WmsWareOrderTaskDetail>(WmsWareOrderTaskDetail.class);
        util.exportExcel(response, list, "库存工作单数据");
    }

    /**
     * 获取库存工作单详细信息
     */
    @RequiresPermissions("wms:taskDetail:query")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        return success(wmsWareOrderTaskDetailService.selectWmsWareOrderTaskDetailById(id));
    }

    /**
     * 新增库存工作单
     */
    @RequiresPermissions("wms:taskDetail:add")
    @Log(title = "库存工作单", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody WmsWareOrderTaskDetail wmsWareOrderTaskDetail)
    {
        return toAjax(wmsWareOrderTaskDetailService.insertWmsWareOrderTaskDetail(wmsWareOrderTaskDetail));
    }

    /**
     * 修改库存工作单
     */
    @RequiresPermissions("wms:taskDetail:edit")
    @Log(title = "库存工作单", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody WmsWareOrderTaskDetail wmsWareOrderTaskDetail)
    {
        return toAjax(wmsWareOrderTaskDetailService.updateWmsWareOrderTaskDetail(wmsWareOrderTaskDetail));
    }

    /**
     * 删除库存工作单
     */
    @RequiresPermissions("wms:taskDetail:remove")
    @Log(title = "库存工作单", businessType = BusinessType.DELETE)
	@DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        return toAjax(wmsWareOrderTaskDetailService.deleteWmsWareOrderTaskDetailByIds(ids));
    }
}
