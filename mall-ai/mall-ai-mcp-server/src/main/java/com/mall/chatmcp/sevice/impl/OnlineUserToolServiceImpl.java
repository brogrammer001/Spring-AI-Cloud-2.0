package com.mall.chatmcp.sevice.impl;

import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.system.api.RemoteUserOnlineService;
import com.mall.system.api.domain.SysUserOnline;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 在线用户管理工具
 */
@Service
public class OnlineUserToolServiceImpl extends BaseToolServiceImpl {

    @Autowired
    private RemoteUserOnlineService remoteUserOnlineService;

    @Tool(description = "强制退出在线用户（使其登录立即失效）。参数：用户名(userName)或会话编号(tokenId)。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult forceLogoutOnlineUser(
            @ToolParam(required = false, description = "用户名，精确匹配") String userName,
            @ToolParam(required = false, description = "会话编号，选择记录后自动回传，无需手动填写") String tokenId,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("userName", userName);
        values.put("tokenId", tokenId);
        if (tokenId != null && !tokenId.isEmpty()) {
            if (!Boolean.TRUE.equals(confirmed)) {
                return confirmResult("forceLogoutOnlineUser", "delete", "确认强退用户",
                    "即将强退所选会话，该用户将立即退出登录，请确认是否继续。", values);
            }
            return executeWithErrorHandling(() -> forceLogoutByTokenId(tokenId), "强退用户");
        }
        if (userName == null || userName.isEmpty()) {
            return formMissing("用户名不能为空，请补充", values, "userName");
        }
        if (!Boolean.TRUE.equals(confirmed)) {
            return confirmResult("forceLogoutOnlineUser", "delete", "确认强退用户",
                "即将强退用户「" + userName + "」的在线会话，该用户将立即退出登录，请确认是否继续。", values);
        }
        return executeWithErrorHandling(() -> {
            List<SysUserOnline> onlineUsers = getOnlineUsersByName(userName);
            if (onlineUsers.isEmpty()) {
                return AjaxResult.error("用户当前不在线：" + userName);
            }
            if (onlineUsers.size() > 1) {
                return formSelect("用户「" + userName + "」存在 " + onlineUsers.size() + " 个在线会话，请选择要强退的会话：",
                    values, onlineUsers, SysUserOnline::getTokenId, this::onlineLabel, "tokenId", "会话");
            }
            return forceLogoutByTokenId(onlineUsers.getFirst().getTokenId());
        }, "强退用户");
    }

    private AjaxResult forceLogoutByTokenId(String tokenId) {
        R<Boolean> result = remoteUserOnlineService.forceLogout(tokenId);
        return result.getCode() == 200 && Boolean.TRUE.equals(result.getData()) ? AjaxResult.success("强退成功") : AjaxResult.error(result.getMsg());
    }

    private List<SysUserOnline> getOnlineUsersByName(String userName) {
        SysUserOnline query = new SysUserOnline();
        query.setUserName(userName);
        R<List<SysUserOnline>> result = remoteUserOnlineService.getOnlineList(query);
        if (result.getCode() == 200 && result.getData() != null) {
            return result.getData().stream().filter(u -> userName.equals(u.getUserName())).toList();
        }
        return List.of();
    }

    private String onlineLabel(SysUserOnline u) {
        return "用户：" + u.getUserName()
            + "，IP：" + (u.getIpaddr() != null ? u.getIpaddr() : "无")
            + "，登录地点：" + (u.getLoginLocation() != null ? u.getLoginLocation() : "无")
            + "，浏览器：" + (u.getBrowser() != null ? u.getBrowser() : "无");
    }
}
