package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.domain.ms.MallCouponBo;
import com.mall.chatmcp.domain.ms.MsCoupon;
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
import java.util.regex.Pattern;

/**
 * 商城优惠券工具
 */
@Service
public class MallCouponToolServiceImpl extends BaseToolServiceImpl {

    private static final String[][] OPS_COUPON = {
        {"add", "新增"},
        {"update", "修改"},
        {"delete", "删除"}
    };

    private static final Pattern DATE_TIME_PATTERN =
        Pattern.compile("^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}$");

    @Resource
    private RemoteMsService remoteMsService;

    @Tool(name = "优惠券管理", description = "新增/修改/删除优惠券。operationType：add / update / delete；couponList：优惠券列表；新增必填 couponName、amount、num、startTime、endTime（格式 yyyy-MM-dd HH:mm:ss）；修改和删除需 id 或 couponName。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult batchCouponManage(
            @ToolParam(description = "操作类型：add 新增 / update 修改 / delete 删除") String operationType,
            @ToolParam(description = "优惠券列表") List<MallCouponBo> couponList,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_COUPON);
            }
            String op = operationType.trim().toLowerCase();
            if (!"add".equals(op) && !"update".equals(op) && !"delete".equals(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete");
            }
            AjaxResult sizeCheck = checkBatchSize(couponList, "优惠券");
            if (sizeCheck != null) {
                return sizeCheck;
            }
            List<Map<String, Object>> resolved = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            for (MallCouponBo item : couponList) {
                if ("add".equals(op)) {
                    String invalid = validateForAdd(item);
                    if (invalid != null) {
                        return AjaxResult.error(invalid);
                    }
                } else {
                    if (item.getId() == null && (item.getCouponName() == null || item.getCouponName().isBlank())) {
                        return AjaxResult.error("修改或删除优惠券需提供 id 或 couponName");
                    }
                    if (item.getId() == null) {
                        R<List<MsCoupon>> result = remoteMsService.listCoupon(item.getCouponName());
                        if (result.getCode() != 200 || result.getData() == null) {
                            return AjaxResult.error(result.getMsg());
                        }
                        List<MsCoupon> matches = result.getData().stream()
                            .filter(coupon -> Objects.equals(item.getCouponName(), coupon.couponName()))
                            .toList();
                        if (matches.isEmpty()) {
                            return AjaxResult.error("优惠券不存在：" + item.getCouponName());
                        }
                        if (matches.size() > 1) {
                            return AjaxResult.error("优惠券名称重复，请提供 id：" + item.getCouponName());
                        }
                        item.setId(matches.getFirst().id());
                    }
                    if ("update".equals(op) && item.getStartTime() != null && !item.getStartTime().isBlank()
                            && !DATE_TIME_PATTERN.matcher(item.getStartTime()).matches()) {
                        return AjaxResult.error("开始时间格式应为 yyyy-MM-dd HH:mm:ss：" + item.getStartTime());
                    }
                    if ("update".equals(op) && item.getEndTime() != null && !item.getEndTime().isBlank()
                            && !DATE_TIME_PATTERN.matcher(item.getEndTime()).matches()) {
                        return AjaxResult.error("结束时间格式应为 yyyy-MM-dd HH:mm:ss：" + item.getEndTime());
                    }
                }
                Map<String, Object> target = new LinkedHashMap<>();
                target.put("id", item.getId());
                target.put("couponName", item.getCouponName());
                target.put("amount", item.getAmount());
                target.put("num", item.getNum());
                target.put("publishCount", item.getPublishCount());
                target.put("perLimit", item.getPerLimit());
                target.put("minPoint", item.getMinPoint());
                target.put("couponType", item.getCouponType());
                target.put("useType", item.getUseType());
                target.put("publish", item.getPublish());
                target.put("startTime", item.getStartTime());
                target.put("endTime", item.getEndTime());
                target.put("note", item.getNote());
                resolved.add(target);
                labels.add(item.getCouponName() == null || item.getCouponName().isBlank()
                    ? "ID=" + item.getId() : item.getCouponName());
            }
            String action = "add".equals(op) ? "新增" : ("update".equals(op) ? "修改" : "删除");
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("operationType", op);
                args.put("couponList", resolved);
                return confirmResult("优惠券管理", op, "确认批量" + action + "优惠券",
                    "即将" + action + " " + labels.size() + " 张优惠券：" + joinNames(labels) + "，请确认是否继续。", args);
            }
            if ("delete".equals(op)) {
                List<Long> ids = couponList.stream().map(MallCouponBo::getId).toList();
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("ids", ids);
                R<Integer> result = remoteMsService.deleteCoupons(body);
                if (result.getCode() != 200) {
                    return AjaxResult.error(result.getMsg());
                }
                return AjaxResult.success("成功删除 " + result.getData() + " 张优惠券");
            }
            int success = 0;
            List<String> failures = new ArrayList<>();
            for (MallCouponBo item : couponList) {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("id", item.getId());
                body.put("couponName", item.getCouponName());
                body.put("amount", item.getAmount());
                body.put("num", item.getNum());
                body.put("publishCount", item.getPublishCount());
                body.put("perLimit", item.getPerLimit());
                body.put("minPoint", item.getMinPoint());
                body.put("couponType", item.getCouponType());
                body.put("useType", item.getUseType());
                body.put("publish", item.getPublish());
                body.put("startTime", item.getStartTime());
                body.put("endTime", item.getEndTime());
                body.put("note", item.getNote());
                R<Long> result = remoteMsService.saveCoupon(body);
                if (result.getCode() == 200) {
                    success++;
                } else {
                    failures.add((item.getCouponName() == null ? "ID=" + item.getId() : item.getCouponName())
                        + "：" + result.getMsg());
                }
            }
            if (failures.isEmpty()) {
                return AjaxResult.success("成功" + action + " " + success + " 张优惠券");
            }
            return AjaxResult.success("成功" + action + " " + success + " 张优惠券，失败 " + failures.size()
                + " 张：" + String.join("；", failures));
        }, "优惠券管理");
    }

    private String validateForAdd(MallCouponBo item) {
        if (item.getCouponName() == null || item.getCouponName().isBlank()) {
            return "优惠券名称不能为空";
        }
        if (item.getAmount() == null || item.getAmount().compareTo(BigDecimal.ZERO) < 0) {
            return "优惠券金额不能为空且不能小于 0：" + item.getCouponName();
        }
        if (item.getNum() == null || item.getNum() <= 0) {
            return "发行数量必须大于 0：" + item.getCouponName();
        }
        if (item.getStartTime() == null || !DATE_TIME_PATTERN.matcher(item.getStartTime()).matches()) {
            return "开始时间格式应为 yyyy-MM-dd HH:mm:ss：" + item.getCouponName();
        }
        if (item.getEndTime() == null || !DATE_TIME_PATTERN.matcher(item.getEndTime()).matches()) {
            return "结束时间格式应为 yyyy-MM-dd HH:mm:ss：" + item.getCouponName();
        }
        return null;
    }
}
