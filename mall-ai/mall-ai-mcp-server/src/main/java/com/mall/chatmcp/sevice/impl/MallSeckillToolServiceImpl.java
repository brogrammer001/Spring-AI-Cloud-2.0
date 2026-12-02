package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.domain.ms.MallSeckillPromotionBo;
import com.mall.chatmcp.domain.ms.MsSeckillPromotion;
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
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 商城秒杀活动工具
 */
@Service
public class MallSeckillToolServiceImpl extends BaseToolServiceImpl {

    private static final String[][] OPS_SEC_KILL = {
        {"add", "新增"},
        {"update", "修改"},
        {"delete", "删除"}
    };

    private static final Pattern DATE_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    @Resource
    private RemoteMsService remoteMsService;

    @Tool(name = "秒杀活动管理", description = "新增/修改/删除秒杀活动。operationType：add / update / delete；promotionList：活动列表；日期格式 yyyy-MM-dd；新增必填 title、startTime、endTime；修改和删除需 id 或 title；status：0 下线，1 上线。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult batchSeckillManage(
            @ToolParam(description = "操作类型：add 新增 / update 修改 / delete 删除") String operationType,
            @ToolParam(description = "秒杀活动列表") List<MallSeckillPromotionBo> promotionList,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_SEC_KILL);
            }
            String op = operationType.trim().toLowerCase();
            if (!"add".equals(op) && !"update".equals(op) && !"delete".equals(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete");
            }
            AjaxResult sizeCheck = checkBatchSize(promotionList, "秒杀活动");
            if (sizeCheck != null) {
                return sizeCheck;
            }
            List<Map<String, Object>> resolved = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            for (MallSeckillPromotionBo item : promotionList) {
                if ("add".equals(op)) {
                    String invalid = validateForAdd(item);
                    if (invalid != null) {
                        return AjaxResult.error(invalid);
                    }
                } else {
                    if (item.getId() == null && (item.getTitle() == null || item.getTitle().isBlank())) {
                        return AjaxResult.error("修改或删除秒杀活动需提供 id 或 title");
                    }
                    if (item.getId() == null) {
                        R<List<MsSeckillPromotion>> result = remoteMsService.listPromotions(item.getTitle());
                        if (result.getCode() != 200 || result.getData() == null) {
                            return AjaxResult.error(result.getMsg());
                        }
                        List<MsSeckillPromotion> matches = result.getData().stream()
                            .filter(promotion -> Objects.equals(item.getTitle(), promotion.title()))
                            .toList();
                        if (matches.isEmpty()) {
                            return AjaxResult.error("秒杀活动不存在：" + item.getTitle());
                        }
                        if (matches.size() > 1) {
                            return AjaxResult.error("秒杀活动标题重复，请提供 id：" + item.getTitle());
                        }
                        item.setId(matches.getFirst().id());
                    }
                    if (item.getStartTime() != null && !item.getStartTime().isBlank()
                            && !DATE_PATTERN.matcher(item.getStartTime()).matches()) {
                        return AjaxResult.error("开始日期格式应为 yyyy-MM-dd：" + item.getStartTime());
                    }
                    if (item.getEndTime() != null && !item.getEndTime().isBlank()
                            && !DATE_PATTERN.matcher(item.getEndTime()).matches()) {
                        return AjaxResult.error("结束日期格式应为 yyyy-MM-dd：" + item.getEndTime());
                    }
                }
                Map<String, Object> target = new LinkedHashMap<>();
                target.put("id", item.getId());
                target.put("title", item.getTitle());
                target.put("startTime", item.getStartTime());
                target.put("endTime", item.getEndTime());
                target.put("status", item.getStatus());
                resolved.add(target);
                labels.add(item.getTitle() == null || item.getTitle().isBlank()
                    ? "ID=" + item.getId() : item.getTitle());
            }
            String action = "add".equals(op) ? "新增" : ("update".equals(op) ? "修改" : "删除");
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("operationType", op);
                args.put("promotionList", resolved);
                return confirmResult("秒杀活动管理", op, "确认批量" + action + "秒杀活动",
                    "即将" + action + " " + labels.size() + " 个秒杀活动：" + joinNames(labels) + "，请确认是否继续。", args);
            }
            if ("delete".equals(op)) {
                List<Long> ids = promotionList.stream().map(MallSeckillPromotionBo::getId).toList();
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("ids", ids);
                R<Integer> result = remoteMsService.deletePromotions(body);
                if (result.getCode() != 200) {
                    return AjaxResult.error(result.getMsg());
                }
                return AjaxResult.success("成功删除 " + result.getData() + " 个秒杀活动");
            }
            int success = 0;
            List<String> failures = new ArrayList<>();
            for (MallSeckillPromotionBo item : promotionList) {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("id", item.getId());
                body.put("title", item.getTitle());
                body.put("startTime", item.getStartTime());
                body.put("endTime", item.getEndTime());
                body.put("status", item.getStatus());
                R<Long> result = remoteMsService.savePromotion(body);
                if (result.getCode() == 200) {
                    success++;
                } else {
                    failures.add((item.getTitle() == null ? "ID=" + item.getId() : item.getTitle())
                        + "：" + result.getMsg());
                }
            }
            if (failures.isEmpty()) {
                return AjaxResult.success("成功" + action + " " + success + " 个秒杀活动");
            }
            return AjaxResult.success("成功" + action + " " + success + " 个秒杀活动，失败 " + failures.size()
                + " 个：" + String.join("；", failures));
        }, "秒杀活动管理");
    }

    private String validateForAdd(MallSeckillPromotionBo item) {
        if (item.getTitle() == null || item.getTitle().isBlank()) {
            return "活动标题不能为空";
        }
        if (item.getStartTime() == null || !DATE_PATTERN.matcher(item.getStartTime()).matches()) {
            return "开始日期格式应为 yyyy-MM-dd：" + item.getTitle();
        }
        if (item.getEndTime() == null || !DATE_PATTERN.matcher(item.getEndTime()).matches()) {
            return "结束日期格式应为 yyyy-MM-dd：" + item.getTitle();
        }
        return null;
    }
}
