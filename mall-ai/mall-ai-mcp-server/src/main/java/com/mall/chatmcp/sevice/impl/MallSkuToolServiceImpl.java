package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.domain.ms.MallSkuBo;
import com.mall.chatmcp.domain.ms.MsSkuInfo;
import com.mall.chatmcp.remote.RemoteMsService;
import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import jakarta.annotation.Resource;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 商城商品SKU工具
 */
@Service
public class MallSkuToolServiceImpl extends BaseToolServiceImpl {

    @Resource
    private RemoteMsService remoteMsService;

    @Tool(name = "商品SKU管理", description = "新增/修改/删除商品SKU。operationType：add 新增 / update 修改 / delete 删除；skuList：SKU列表；新增必填 spuId、skuName，price 不能为负；修改和删除需 id 或 skuName（名称重复时请使用 id）。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult batchSkuManage(
            @ToolParam(description = "操作类型：add 新增 / update 修改 / delete 删除") String operationType,
            @ToolParam(description = "SKU列表") List<MallSkuBo> skuList,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_CRUD);
            }
            String op = operationType.trim().toLowerCase();
            if (!"add".equals(op) && !"update".equals(op) && !"delete".equals(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete");
            }
            AjaxResult sizeCheck = checkBatchSize(skuList, "SKU");
            if (sizeCheck != null) {
                return sizeCheck;
            }
            List<Map<String, Object>> resolved = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            for (MallSkuBo item : skuList) {
                if ("add".equals(op)) {
                    if (item.getSpuId() == null) {
                        return AjaxResult.error("新增SKU必须提供所属商品 spuId");
                    }
                    if (item.getSkuName() == null || item.getSkuName().isBlank()) {
                        return AjaxResult.error("新增SKU必须提供 skuName");
                    }
                    if (item.getPrice() != null && item.getPrice().compareTo(BigDecimal.ZERO) < 0) {
                        return AjaxResult.error("SKU价格不能小于 0：" + item.getSkuName());
                    }
                } else {
                    if (item.getId() == null && (item.getSkuName() == null || item.getSkuName().isBlank())) {
                        return AjaxResult.error("修改或删除SKU需提供 id 或 skuName");
                    }
                    if (item.getPrice() != null && item.getPrice().compareTo(BigDecimal.ZERO) < 0) {
                        return AjaxResult.error("SKU价格不能小于 0：" + item.getSkuName());
                    }
                    if (item.getId() == null) {
                        R<List<MsSkuInfo>> result = remoteMsService.listSku(item.getSkuName());
                        if (result.getCode() != 200 || result.getData() == null) {
                            return AjaxResult.error(result.getMsg());
                        }
                        List<MsSkuInfo> matches = result.getData().stream()
                            .filter(sku -> Objects.equals(item.getSkuName(), sku.skuName()))
                            .toList();
                        if (matches.isEmpty()) {
                            return AjaxResult.error("SKU不存在：" + item.getSkuName());
                        }
                        if (matches.size() > 1) {
                            return AjaxResult.error("SKU名称重复，请提供 id：" + item.getSkuName());
                        }
                        item.setId(matches.getFirst().skuId());
                    }
                }
                Map<String, Object> target = new LinkedHashMap<>();
                target.put("id", item.getId());
                target.put("spuId", item.getSpuId());
                target.put("skuName", item.getSkuName());
                target.put("price", item.getPrice());
                target.put("skuTitle", item.getSkuTitle());
                target.put("skuSubtitle", item.getSkuSubtitle());
                target.put("skuDefaultImg", item.getSkuDefaultImg());
                target.put("saleCount", item.getSaleCount());
                resolved.add(target);
                labels.add(item.getSkuName() == null || item.getSkuName().isBlank()
                    ? "ID=" + item.getId() : item.getSkuName());
            }
            String action = "add".equals(op) ? "新增" : ("update".equals(op) ? "修改" : "删除");
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("operationType", op);
                args.put("skuList", resolved);
                return confirmResult("商品SKU管理", op, "确认批量" + action + "SKU",
                    "即将" + action + " " + labels.size() + " 个SKU：" + joinNames(labels) + "，请确认是否继续。", args);
            }
            if ("delete".equals(op)) {
                List<Long> ids = skuList.stream().map(MallSkuBo::getId).toList();
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("ids", ids);
                R<Integer> result = remoteMsService.deleteSkus(body);
                if (result.getCode() != 200) {
                    return AjaxResult.error(result.getMsg());
                }
                return AjaxResult.success("成功删除 " + result.getData() + " 个SKU");
            }
            int success = 0;
            List<String> failures = new ArrayList<>();
            for (MallSkuBo item : skuList) {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("id", item.getId());
                body.put("spuId", item.getSpuId());
                body.put("skuName", item.getSkuName());
                body.put("price", item.getPrice());
                body.put("skuTitle", item.getSkuTitle());
                body.put("skuSubtitle", item.getSkuSubtitle());
                body.put("skuDefaultImg", item.getSkuDefaultImg());
                body.put("saleCount", item.getSaleCount());
                R<Long> result = remoteMsService.saveSku(body);
                if (result.getCode() == 200) {
                    success++;
                } else {
                    failures.add((item.getSkuName() == null ? "ID=" + item.getId() : item.getSkuName())
                        + "：" + result.getMsg());
                }
            }
            if (failures.isEmpty()) {
                return AjaxResult.success("成功" + action + " " + success + " 个SKU");
            }
            return AjaxResult.success("成功" + action + " " + success + " 个SKU，失败 " + failures.size()
                + " 个：" + String.join("；", failures));
        }, "商品SKU管理");
    }
}
