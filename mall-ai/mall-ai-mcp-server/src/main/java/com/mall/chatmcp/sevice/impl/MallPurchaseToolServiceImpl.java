package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.domain.ms.MallPurchaseBo;
import com.mall.chatmcp.domain.ms.MallPurchaseDetailBo;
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

/**
 * 商城采购工具
 */
@Service
public class MallPurchaseToolServiceImpl extends BaseToolServiceImpl {

    @Resource
    private RemoteMsService remoteMsService;

    @Tool(name = "采购单创建", description = "创建采购单及采购明细：需提供仓库ID和明细列表（skuId、skuNum、skuPrice）；总金额不填时按明细自动汇总。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult createPurchase(
            @ToolParam(description = "仓库ID") Long wareId,
            @ToolParam(description = "采购人姓名，可选") String assigneeName,
            @ToolParam(description = "采购人电话，可选") String phone,
            @ToolParam(description = "优先级，可选") Long priority,
            @ToolParam(description = "采购总金额，不填自动按明细汇总") BigDecimal amount,
            @ToolParam(description = "采购明细列表，元素包含 skuId、skuNum、skuPrice") List<MallPurchaseDetailBo> details,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (wareId == null) {
                return AjaxResult.error("仓库ID不能为空");
            }
            if (details == null || details.isEmpty()) {
                return AjaxResult.error("采购明细不能为空");
            }
            if (details.size() > 100) {
                return AjaxResult.error("采购明细不能超过 100 条");
            }
            BigDecimal total = BigDecimal.ZERO;
            for (MallPurchaseDetailBo detail : details) {
                if (detail.getSkuId() == null) {
                    return AjaxResult.error("采购明细的 skuId 不能为空");
                }
                if (detail.getSkuNum() == null || detail.getSkuNum() <= 0) {
                    return AjaxResult.error("采购数量必须大于 0，SKU：" + detail.getSkuId());
                }
                if (detail.getSkuPrice() != null && detail.getSkuPrice().compareTo(BigDecimal.ZERO) < 0) {
                    return AjaxResult.error("采购单价不能小于 0，SKU：" + detail.getSkuId());
                }
                if (detail.getSkuPrice() != null) {
                    total = total.add(BigDecimal.valueOf(detail.getSkuNum())
                        .multiply(detail.getSkuPrice()));
                }
            }
            BigDecimal finalAmount = amount == null ? total : amount;
            List<Map<String, Object>> resolvedDetails = new ArrayList<>();
            for (MallPurchaseDetailBo detail : details) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("skuId", detail.getSkuId());
                item.put("skuNum", detail.getSkuNum());
                item.put("skuPrice", detail.getSkuPrice());
                resolvedDetails.add(item);
            }
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("wareId", wareId);
                args.put("assigneeName", assigneeName);
                args.put("phone", phone);
                args.put("priority", priority);
                args.put("amount", finalAmount);
                args.put("details", resolvedDetails);
                return confirmResult("采购单创建", "create", "确认创建采购单",
                    "即将在仓库 " + wareId + " 创建采购单，共 " + details.size() + " 条明细，总金额：" + finalAmount
                        + "，请确认是否继续。", args);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("wareId", wareId);
            body.put("assigneeName", assigneeName);
            body.put("phone", phone);
            body.put("priority", priority);
            body.put("amount", finalAmount);
            body.put("details", resolvedDetails);
            R<Long> result = remoteMsService.createPurchase(body);
            if (result.getCode() != 200) {
                return AjaxResult.error(result.getMsg());
            }
            return AjaxResult.success("采购单创建成功，采购单ID：" + result.getData()
                + "，明细 " + details.size() + " 条，总金额：" + finalAmount);
        }, "采购单创建");
    }
}
