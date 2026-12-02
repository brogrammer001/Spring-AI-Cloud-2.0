package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.domain.ms.MsMember;
import com.mall.chatmcp.remote.RemoteMsService;
import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import jakarta.annotation.Resource;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 商城会员工具
 */
@Service
public class MallMemberToolServiceImpl extends BaseToolServiceImpl {

    private static final String[][] OPS_MEMBER = {
        {"freeze", "冻结"},
        {"unfreeze", "解冻"},
        {"update", "修改等级或积分"}
    };

    @Resource
    private RemoteMsService remoteMsService;

    @Tool(name = "会员管理", description = "冻结/解冻会员，或修改会员等级与积分。operationType：freeze 冻结 / unfreeze 解冻 / update 修改；id 或 username 定位会员；update 时 levelId、integration、growth 至少提供一个，积分和成长值不能为负。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult manageMember(
            @ToolParam(description = "会员ID，优先使用") Long id,
            @ToolParam(description = "用户名，未提供会员ID时使用") String username,
            @ToolParam(description = "操作类型：freeze 冻结 / unfreeze 解冻 / update 修改等级或积分") String operationType,
            @ToolParam(description = "会员等级ID，update 时可选") Long levelId,
            @ToolParam(description = "积分，update 时可选，不能为负") Long integration,
            @ToolParam(description = "成长值，update 时可选，不能为负") Long growth,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_MEMBER);
            }
            String op = operationType.trim().toLowerCase();
            if (!"freeze".equals(op) && !"unfreeze".equals(op) && !"update".equals(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：freeze、unfreeze、update");
            }
            MsMember member;
            if (id != null) {
                R<MsMember> result = remoteMsService.getMember(id);
                if (result.getCode() != 200 || result.getData() == null) {
                    return AjaxResult.error(result.getMsg());
                }
                member = result.getData();
            } else {
                if (username == null || username.isBlank()) {
                    return AjaxResult.error("请提供会员ID或用户名");
                }
                String keyword = username.trim();
                R<List<MsMember>> result = remoteMsService.listMember(keyword);
                if (result.getCode() != 200 || result.getData() == null) {
                    return AjaxResult.error(result.getMsg());
                }
                List<MsMember> matches = result.getData().stream()
                    .filter(item -> Objects.equals(keyword, item.username()))
                    .toList();
                if (matches.isEmpty()) {
                    return AjaxResult.error("会员不存在：" + keyword);
                }
                if (matches.size() > 1) {
                    return AjaxResult.error("用户名匹配到多个会员，请提供会员ID：" + keyword);
                }
                member = matches.getFirst();
            }
            Long status = null;
            StringBuilder change = new StringBuilder();
            if ("freeze".equals(op)) {
                status = 1L;
                change.append("状态改为冻结");
            } else if ("unfreeze".equals(op)) {
                status = 0L;
                change.append("状态改为正常");
            } else {
                if (levelId == null && integration == null && growth == null) {
                    return AjaxResult.error("修改会员需至少提供 levelId、integration、growth 之一");
                }
                if (integration != null && integration < 0) {
                    return AjaxResult.error("积分不能小于 0");
                }
                if (growth != null && growth < 0) {
                    return AjaxResult.error("成长值不能小于 0");
                }
                if (levelId != null) {
                    change.append("等级ID=").append(levelId);
                }
                if (integration != null) {
                    change.append(change.length() > 0 ? "，" : "").append("积分=").append(integration);
                }
                if (growth != null) {
                    change.append(change.length() > 0 ? "，" : "").append("成长值=").append(growth);
                }
            }
            String action = "freeze".equals(op) ? "冻结" : ("unfreeze".equals(op) ? "解冻" : "修改");
            String memberName = member.username() == null || member.username().isBlank()
                ? "ID=" + member.id() : member.username();
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("id", member.id());
                args.put("username", member.username());
                args.put("operationType", op);
                args.put("levelId", levelId);
                args.put("integration", integration);
                args.put("growth", growth);
                return confirmResult("会员管理", op, "确认" + action + "会员",
                    "即将" + action + "会员 " + memberName + "（" + change + "），请确认是否继续。", args);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("id", member.id());
            if (status != null) {
                body.put("status", status);
            }
            if (levelId != null) {
                body.put("levelId", levelId);
            }
            if (integration != null) {
                body.put("integration", integration);
            }
            if (growth != null) {
                body.put("growth", growth);
            }
            R<Boolean> result = remoteMsService.updateMember(body);
            if (result.getCode() != 200) {
                return AjaxResult.error(result.getMsg());
            }
            return AjaxResult.success("会员 " + memberName + " 已" + action + "（" + change + "）");
        }, "会员管理");
    }
}
