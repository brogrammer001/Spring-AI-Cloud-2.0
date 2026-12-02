package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.domain.ms.MsReturnApply;
import com.mall.chatmcp.remote.RemoteMsService;
import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import jakarta.annotation.Resource;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 商城售后工具
 */
@Service
public class MallAfterSaleToolServiceImpl extends BaseToolServiceImpl {

    private static final String[][] OPS_AUDIT = {
        {"approve", "同意（进入退货中）"},
        {"reject", "拒绝"}
    };

    @Resource
    private RemoteMsService remoteMsService;

    @Tool(name = "售后审核", description = "审核退货退款申请。operationType：approve 同意（状态变为退货中）/ reject 拒绝；id 或 orderSn 定位申请，同一订单存在多条申请时必须提供 id；同意时可填写 refundAmount，不填则沿用申请金额。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult auditReturnApply(
            @ToolParam(description = "售后申请ID，优先使用") Long id,
            @ToolParam(description = "订单号，未提供售后申请ID时使用") String orderSn,
            @ToolParam(description = "审核结果：approve 同意 / reject 拒绝") String operationType,
            @ToolParam(description = "退款金额，同意时可选，不填使用申请金额") BigDecimal refundAmount,
            @ToolParam(description = "处理备注") String handleNote,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (id == null && (orderSn == null || orderSn.isBlank())) {
                return AjaxResult.error("请提供售后申请ID或订单号");
            }
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_AUDIT);
            }
            String op = operationType.trim().toLowerCase();
            boolean approve = "approve".equals(op);
            if (!approve && !"reject".equals(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：approve、reject");
            }
            if (refundAmount != null && refundAmount.compareTo(BigDecimal.ZERO) < 0) {
                return AjaxResult.error("退款金额不能小于 0");
            }
            MsReturnApply apply;
            if (id != null) {
                R<MsReturnApply> result = remoteMsService.getReturnApply(id);
                if (result.getCode() != 200 || result.getData() == null) {
                    return AjaxResult.error(result.getMsg());
                }
                apply = result.getData();
            } else {
                R<List<MsReturnApply>> result = remoteMsService.listReturnApply(orderSn.trim());
                if (result.getCode() != 200 || result.getData() == null) {
                    return AjaxResult.error(result.getMsg());
                }
                List<MsReturnApply> matches = result.getData().stream()
                    .filter(item -> Objects.equals(orderSn.trim(), item.orderSn()))
                    .toList();
                if (matches.isEmpty()) {
                    return AjaxResult.error("订单不存在售后申请：" + orderSn);
                }
                if (matches.size() > 1) {
                    return AjaxResult.error("该订单存在多条售后申请，请提供售后申请ID");
                }
                apply = matches.getFirst();
            }
            if (apply.status() == null || apply.status() != 0) {
                return AjaxResult.error("该售后申请已处理，当前状态：" + apply.status());
            }
            String action = approve ? "同意" : "拒绝";
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("id", apply.id());
                args.put("orderSn", apply.orderSn());
                args.put("operationType", op);
                args.put("refundAmount", refundAmount);
                args.put("handleNote", handleNote);
                String amountText = refundAmount == null
                    ? "沿用申请金额 " + apply.returnAmount() : "退款金额 " + refundAmount;
                return confirmResult("售后审核", op, "确认" + action + "售后申请",
                    "即将" + action + "订单 " + apply.orderSn() + " 的售后申请（" + amountText
                        + "，备注：" + (handleNote == null || handleNote.isBlank() ? "无" : handleNote)
                        + "），请确认是否继续。", args);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("id", apply.id());
            body.put("status", approve ? 1 : 3);
            body.put("handleNote", handleNote);
            if (approve && refundAmount != null) {
                body.put("returnAmount", refundAmount);
            }
            R<Boolean> result = remoteMsService.auditReturnApply(body);
            if (result.getCode() != 200) {
                return AjaxResult.error(result.getMsg());
            }
            return AjaxResult.success("订单 " + apply.orderSn() + " 的售后申请已" + action);
        }, "售后审核");
    }
}
