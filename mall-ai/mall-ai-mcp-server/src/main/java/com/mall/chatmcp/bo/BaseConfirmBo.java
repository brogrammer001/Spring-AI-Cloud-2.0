package com.mall.chatmcp.bo;

import org.springframework.ai.tool.annotation.ToolParam;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.mall.common.core.annotation.FieldRemark;

import java.util.List;

/**
 * 变更类工具参数基类：携带用户二次确认标志 + 消歧表单选择动作
 */
public class BaseConfirmBo {

    @FieldRemark(name = "用户确认标志", excludeForm = true)
    @JsonPropertyDescription("用户确认标志：用户在前端点击同意按钮后为true。未确认的变更操作会返回确认提示，AI不要自行设置该值")
    @ToolParam(required = false)
    private Boolean confirmed;

    /** 消歧表单动作：select 单选 / selectAll 全选，由前端填写 */
    @FieldRemark(name = "选择动作", excludeForm = true)
    @ToolParam(required = false)
    private String action;

    /** 全选删除时选中的记录名称列表，由前端填写 */
    @FieldRemark(name = "已选记录", excludeForm = true)
    @ToolParam(required = false)
    private List<String> selectedNames;

    public Boolean getConfirmed() {
        return confirmed;
    }

    public void setConfirmed(Boolean confirmed) {
        this.confirmed = confirmed;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public List<String> getSelectedNames() {
        return selectedNames;
    }

    public void setSelectedNames(List<String> selectedNames) {
        this.selectedNames = selectedNames;
    }
}
