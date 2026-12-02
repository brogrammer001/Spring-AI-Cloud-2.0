package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.domain.ms.MsSpuInfo;
import com.mall.chatmcp.domain.ms.ProductSpuTargetBo;
import com.mall.chatmcp.remote.RemoteMsService;
import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import jakarta.annotation.Resource;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 商城商品工具
 */
@Service
public class MallProductToolServiceImpl extends BaseToolServiceImpl {

    private static final String[][] OPS_PUBLISH = {
        {"publish", "上架"},
        {"unpublish", "下架"}
    };

    @Resource
    private RemoteMsService remoteMsService;

    @Tool(name = "商品上下架", description = "批量上架或下架商品。operationType：publish 上架 / unpublish 下架；spuList：商品列表，每个元素提供 spuId 或 spuName（名称重复时请使用 spuId）。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult batchProductPublish(
            @ToolParam(description = "操作类型：publish 上架 / unpublish 下架") String operationType,
            @ToolParam(description = "商品列表，元素包含 spuId 或 spuName") List<ProductSpuTargetBo> spuList,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_PUBLISH);
            }
            String op = operationType.trim().toLowerCase();
            boolean publish = "publish".equals(op);
            if (!publish && !"unpublish".equals(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：publish、unpublish");
            }
            AjaxResult sizeCheck = checkBatchSize(spuList, "商品");
            if (sizeCheck != null) {
                return sizeCheck;
            }
            List<Map<String, Object>> resolved = new ArrayList<>();
            List<Long> ids = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            for (ProductSpuTargetBo item : spuList) {
                Long id = item.getSpuId();
                String name = item.getSpuName();
                String displayName = name;
                if (id == null) {
                    if (name == null || name.isBlank()) {
                        return AjaxResult.error("每个商品需提供 spuId 或 spuName");
                    }
                    final String keyword = name;
                    R<List<MsSpuInfo>> result = remoteMsService.listSpu(keyword);
                    if (result.getCode() != 200 || result.getData() == null) {
                        return AjaxResult.error(result.getMsg());
                    }
                    List<MsSpuInfo> matches = result.getData().stream()
                        .filter(info -> keyword.equals(info.spuName()))
                        .toList();
                    if (matches.isEmpty()) {
                        return AjaxResult.error("商品不存在：" + keyword);
                    }
                    if (matches.size() > 1) {
                        return AjaxResult.error("商品名称重复，请提供 spuId：" + keyword);
                    }
                    id = matches.getFirst().id();
                    displayName = matches.getFirst().spuName();
                }
                Map<String, Object> target = new LinkedHashMap<>();
                target.put("spuId", id);
                target.put("spuName", displayName);
                resolved.add(target);
                ids.add(id);
                labels.add(displayName == null || displayName.isBlank() ? "ID=" + id : displayName);
            }
            String action = publish ? "上架" : "下架";
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("operationType", op);
                args.put("spuList", resolved);
                return confirmResult("商品上下架", op, "确认批量" + action + "商品",
                    "即将" + action + " " + ids.size() + " 个商品：" + joinNames(labels) + "，请确认是否继续。", args);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("ids", ids);
            body.put("publishStatus", publish ? 1 : 0);
            R<Integer> result = remoteMsService.publishSpu(body);
            if (result.getCode() != 200) {
                return AjaxResult.error(result.getMsg());
            }
            return AjaxResult.success("成功" + action + " " + result.getData() + " 个商品");
        }, "商品上下架");
    }
}
