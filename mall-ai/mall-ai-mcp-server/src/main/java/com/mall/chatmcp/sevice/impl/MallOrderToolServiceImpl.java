package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.domain.ms.MsOrder;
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
 * 商城订单工具
 */
@Service
public class MallOrderToolServiceImpl extends BaseToolServiceImpl {

    @Resource
    private RemoteMsService remoteMsService;

    @Tool(name = "订单发货", description = "按订单号对订单执行发货：仅待发货订单可用，写入物流公司与物流单号，订单状态变为已发货。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult deliverOrder(
            @ToolParam(description = "订单号") String orderSn,
            @ToolParam(description = "物流公司，例如 顺丰速运") String deliveryCompany,
            @ToolParam(description = "物流单号") String deliverySn,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (orderSn == null || orderSn.isBlank()) {
                return AjaxResult.error("订单号不能为空");
            }
            if (deliveryCompany == null || deliveryCompany.isBlank()) {
                return AjaxResult.error("物流公司不能为空");
            }
            if (deliverySn == null || deliverySn.isBlank()) {
                return AjaxResult.error("物流单号不能为空");
            }
            R<MsOrder> orderResult = remoteMsService.getOrderBySn(orderSn.trim());
            if (orderResult.getCode() != 200 || orderResult.getData() == null) {
                return AjaxResult.error(orderResult.getMsg());
            }
            MsOrder order = orderResult.getData();
            if (order.status() != null && order.status() == 2L) {
                return AjaxResult.error("订单已发货：" + orderSn);
            }
            if (order.status() == null || order.status() != 1L) {
                return AjaxResult.error("只有待发货订单可以发货，当前状态：" + order.status());
            }
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("orderSn", orderSn.trim());
                args.put("deliveryCompany", deliveryCompany);
                args.put("deliverySn", deliverySn);
                return confirmResult("订单发货", "deliver", "确认订单发货",
                    "即将对订单 " + orderSn + " 执行发货，物流公司：" + deliveryCompany
                        + "，物流单号：" + deliverySn + "，请确认是否继续。", args);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("orderSn", orderSn.trim());
            body.put("deliveryCompany", deliveryCompany);
            body.put("deliverySn", deliverySn);
            R<Boolean> result = remoteMsService.deliverOrder(body);
            if (result.getCode() != 200) {
                return AjaxResult.error(result.getMsg());
            }
            return AjaxResult.success("订单 " + orderSn + " 发货成功");
        }, "订单发货");
    }

    @Tool(name = "订单关闭", description = "关闭待付款或待发货订单，状态变为已关闭（4），可填写关闭原因。不会自动回补库存。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult closeOrder(
            @ToolParam(description = "订单号") String orderSn,
            @ToolParam(description = "关闭原因，可选") String reason,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (orderSn == null || orderSn.isBlank()) {
                return AjaxResult.error("订单号不能为空");
            }
            R<MsOrder> orderResult = remoteMsService.getOrderBySn(orderSn.trim());
            if (orderResult.getCode() != 200 || orderResult.getData() == null) {
                return AjaxResult.error(orderResult.getMsg());
            }
            MsOrder order = orderResult.getData();
            if (order.status() == null || (order.status() != 0L && order.status() != 1L)) {
                return AjaxResult.error("只有待付款或待发货订单可以关闭，当前状态：" + order.status());
            }
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("orderSn", orderSn.trim());
                args.put("reason", reason);
                String reasonText = reason == null || reason.isBlank() ? "未填写" : reason;
                return confirmResult("订单关闭", "close", "确认关闭订单",
                    "即将关闭订单 " + orderSn + "（关闭原因：" + reasonText + "），关闭后不可恢复，请确认是否继续。", args);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("orderSn", orderSn.trim());
            body.put("reason", reason);
            R<Boolean> result = remoteMsService.closeOrder(body);
            if (result.getCode() != 200) {
                return AjaxResult.error(result.getMsg());
            }
            return AjaxResult.success("订单 " + orderSn + " 已关闭");
        }, "订单关闭");
    }
}
