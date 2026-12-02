package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.domain.ms.MsWareSku;
import com.mall.chatmcp.remote.RemoteMsService;
import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import jakarta.annotation.Resource;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 商城库存工具
 */
@Service
public class MallStockToolServiceImpl extends BaseToolServiceImpl {

    private static final String[][] OPS_STOCK = {
        {"set", "设为指定库存"},
        {"add", "增加库存"},
        {"subtract", "减少库存"}
    };

    @Resource
    private RemoteMsService remoteMsService;

    @Tool(name = "库存调整", description = "调整指定 SKU 在指定仓库的库存。operationType：set 设为 / add 增加 / subtract 减少；quantity 为非负整数；库存不能小于 0，也不能小于锁定库存。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult adjustStock(
            @ToolParam(description = "SKU ID") Long skuId,
            @ToolParam(description = "仓库 ID") Long wareId,
            @ToolParam(description = "操作类型：set 设为 / add 增加 / subtract 减少") String operationType,
            @ToolParam(description = "调整数量，非负整数；set 时为目标库存") Long quantity,
            @ToolParam(description = "调整原因") String reason,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (skuId == null) {
                return AjaxResult.error("SKU ID 不能为空");
            }
            if (wareId == null) {
                return AjaxResult.error("仓库 ID 不能为空");
            }
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_STOCK);
            }
            String op = operationType.trim().toLowerCase();
            if (!"set".equals(op) && !"add".equals(op) && !"subtract".equals(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：set、add、subtract");
            }
            if (quantity == null || quantity < 0) {
                return AjaxResult.error("调整数量必须是非负整数");
            }
            R<MsWareSku> skuResult = remoteMsService.findWareSku(skuId, wareId);
            if (skuResult.getCode() != 200 || skuResult.getData() == null) {
                return AjaxResult.error(skuResult.getMsg());
            }
            MsWareSku sku = skuResult.getData();
            long current = sku.stock() == null ? 0 : sku.stock();
            long locked = sku.stockLocked() == null ? 0 : sku.stockLocked();
            long target = switch (op) {
                case "add" -> current + quantity;
                case "subtract" -> current - quantity;
                default -> quantity;
            };
            if (target < 0) {
                return AjaxResult.error("调整后库存不能小于 0，当前库存：" + current + "，调整数量：" + quantity);
            }
            if (target < locked) {
                return AjaxResult.error("调整后库存不能小于锁定库存：" + locked + "，当前库存：" + current);
            }
            String action = switch (op) {
                case "add" -> "增加";
                case "subtract" -> "减少";
                default -> "设为";
            };
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("skuId", skuId);
                args.put("wareId", wareId);
                args.put("operationType", op);
                args.put("quantity", quantity);
                args.put("reason", reason);
                String reasonText = reason == null || reason.isBlank() ? "未填写" : reason;
                return confirmResult("库存调整", op, "确认调整库存",
                    "即将把仓库 " + wareId + " 的 SKU " + skuId + "（" + sku.skuName() + "）库存从 "
                        + current + " " + action + "为 " + target + "（数量：" + quantity + "，原因：" + reasonText
                        + "，锁定库存：" + locked + "），请确认是否继续。", args);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("id", sku.id());
            body.put("stock", target);
            R<Boolean> result = remoteMsService.updateStock(body);
            if (result.getCode() != 200) {
                return AjaxResult.error(result.getMsg());
            }
            return AjaxResult.success("SKU " + skuId + " 在仓库 " + wareId + " 的库存已从 " + current + " 调整为 " + target);
        }, "库存调整");
    }
}
