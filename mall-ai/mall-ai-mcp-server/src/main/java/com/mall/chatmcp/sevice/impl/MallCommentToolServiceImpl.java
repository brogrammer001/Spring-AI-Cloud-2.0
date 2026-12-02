package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.domain.ms.MallCommentBo;
import com.mall.chatmcp.domain.ms.MsSpuComment;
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
 * 商城商品评价工具
 */
@Service
public class MallCommentToolServiceImpl extends BaseToolServiceImpl {

    private static final String[][] OPS_COMMENT = {
        {"show", "显示"},
        {"hide", "隐藏"},
        {"reply", "回复"},
        {"delete", "删除"}
    };

    @Resource
    private RemoteMsService remoteMsService;

    @Tool(name = "商品评价管理", description = "显示/隐藏/回复/删除商品评价。operationType：show 显示 / hide 隐藏 / reply 回复 / delete 删除；comments：评价列表，commentId 必填，reply 时 content 必填。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult batchCommentManage(
            @ToolParam(description = "操作类型：show 显示 / hide 隐藏 / reply 回复 / delete 删除") String operationType,
            @ToolParam(description = "评价列表") List<MallCommentBo> comments,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_COMMENT);
            }
            String op = operationType.trim().toLowerCase();
            if (!"show".equals(op) && !"hide".equals(op) && !"reply".equals(op) && !"delete".equals(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：show、hide、reply、delete");
            }
            AjaxResult sizeCheck = checkBatchSize(comments, "评价");
            if (sizeCheck != null) {
                return sizeCheck;
            }
            List<Map<String, Object>> resolved = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            for (MallCommentBo item : comments) {
                if (item.getCommentId() == null) {
                    return AjaxResult.error("每条评价需提供 commentId");
                }
                R<MsSpuComment> result = remoteMsService.getComment(item.getCommentId());
                if (result.getCode() != 200 || result.getData() == null) {
                    return AjaxResult.error("评价不存在：" + item.getCommentId());
                }
                if ("reply".equals(op) && (item.getContent() == null || item.getContent().isBlank())) {
                    return AjaxResult.error("回复评价需提供 content：" + item.getCommentId());
                }
                Map<String, Object> target = new LinkedHashMap<>();
                target.put("commentId", item.getCommentId());
                target.put("content", item.getContent());
                resolved.add(target);
                labels.add("ID=" + item.getCommentId());
            }
            String action = "show".equals(op) ? "显示" : ("hide".equals(op) ? "隐藏" : ("reply".equals(op) ? "回复" : "删除"));
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("operationType", op);
                args.put("comments", resolved);
                return confirmResult("商品评价管理", op, "确认批量" + action + "评价",
                    "即将" + action + " " + labels.size() + " 条评价：" + joinNames(labels) + "，请确认是否继续。", args);
            }
            if ("delete".equals(op)) {
                List<Long> ids = comments.stream().map(MallCommentBo::getCommentId).toList();
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("ids", ids);
                R<Integer> result = remoteMsService.deleteComments(body);
                if (result.getCode() != 200) {
                    return AjaxResult.error(result.getMsg());
                }
                return AjaxResult.success("成功删除 " + result.getData() + " 条评价");
            }
            int success = 0;
            List<String> failures = new ArrayList<>();
            for (MallCommentBo item : comments) {
                R<?> result;
                if ("reply".equals(op)) {
                    Map<String, Object> body = new LinkedHashMap<>();
                    body.put("commentId", item.getCommentId());
                    body.put("content", item.getContent());
                    result = remoteMsService.replyComment(body);
                } else {
                    Map<String, Object> body = new LinkedHashMap<>();
                    body.put("id", item.getCommentId());
                    body.put("showStatus", "show".equals(op) ? 1 : 0);
                    result = remoteMsService.updateComment(body);
                }
                if (result.getCode() == 200) {
                    success++;
                } else {
                    failures.add("ID=" + item.getCommentId() + "：" + result.getMsg());
                }
            }
            if (failures.isEmpty()) {
                return AjaxResult.success("成功" + action + " " + success + " 条评价");
            }
            return AjaxResult.success("成功" + action + " " + success + " 条评价，失败 " + failures.size()
                + " 条：" + String.join("；", failures));
        }, "商品评价管理");
    }
}
