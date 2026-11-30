package com.mall.chatmcp.bo;

import org.springframework.ai.tool.annotation.ToolParam;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.mall.common.core.annotation.FieldRemark;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class SysMenuBo extends BaseConfirmBo {

    @FieldRemark(name = "操作类型", readConverterExp = "add=新增,update=修改,delete=删除", excludeForm = true)
    @JsonPropertyDescription("操作类型：add-新增，update-修改，delete-删除")
    @ToolParam(required = false)
    private String operationType;

    @FieldRemark(field = "menuId", column = "menu_id", name = "菜单ID", excludeForm = true)
    @JsonPropertyDescription("菜单ID，选择记录后自动回传，无需手动填写")
    @ToolParam(required = false)
    private Long menuId;

    @FieldRemark(field = "parentId", column = "parent_id", name = "父菜单ID", excludeForm = true)
    @JsonPropertyDescription("父菜单ID，选择父菜单后自动回传，无需手动填写")
    @ToolParam(required = false)
    private Long parentId;

    @FieldRemark(field = "parentName", name = "父菜单名称")
    @JsonPropertyDescription("父菜单名称，为空则为顶级菜单")
    @ToolParam(required = false)
    private String parentName;

    @FieldRemark(field = "menuName", column = "menu_name", name = "菜单名称")
    @NotBlank(message = "菜单名称不能为空")
    @Size(min = 0, max = 50, message = "菜单名称长度不能超过50个字符")
    @JsonPropertyDescription("菜单名称，例如 系统管理、用户管理")
    @ToolParam(required = false)
    private String menuName;

    @FieldRemark(field = "orderNum", column = "order_num", name = "显示顺序")
    @NotNull(message = "显示顺序不能为空")
    @JsonPropertyDescription("显示顺序")
    @ToolParam(required = false)
    private Integer orderNum;

    @FieldRemark(field = "path", column = "path", name = "路由地址")
    @Size(min = 0, max = 200, message = "路由地址长度不能超过200个字符")
    @JsonPropertyDescription("路由地址，例如 system、user")
    @ToolParam(required = false)
    private String path;

    @FieldRemark(field = "component", column = "component", name = "组件路径")
    @JsonPropertyDescription("组件路径，例如 system/user/index")
    @ToolParam(required = false)
    private String component;

    @FieldRemark(field = "menuType", column = "menu_type", name = "菜单类型", readConverterExp = "M=目录,C=菜单,F=按钮")
    @JsonPropertyDescription("菜单类型：M目录 C菜单 F按钮")
    @ToolParam(required = false)
    private String menuType;

    @FieldRemark(field = "status", column = "status", name = "菜单状态", readConverterExp = "0=正常,1=停用", excludeForm = true)
    @JsonPropertyDescription("菜单状态，0正常 1停用")
    @ToolParam(required = false)
    private String status;

    @FieldRemark(field = "perms", column = "perms", name = "权限标识")
    @Size(min = 0, max = 100, message = "权限标识长度不能超过100个字符")
    @JsonPropertyDescription("权限标识，例如 system:user:list")
    @ToolParam(required = false)
    private String perms;

    @FieldRemark(field = "icon", column = "icon", name = "菜单图标")
    @JsonPropertyDescription("菜单图标")
    @ToolParam(required = false)
    private String icon;

    @FieldRemark(field = "remark", column = "remark", name = "备注")
    @JsonPropertyDescription("备注")
    @ToolParam(required = false)
    private String remark;

    public String getOperationType() {
        return operationType;
    }

    public void setOperationType(String operationType) {
        this.operationType = operationType;
    }

    public Long getMenuId() {
        return menuId;
    }

    public void setMenuId(Long menuId) {
        this.menuId = menuId;
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public String getParentName() {
        return parentName;
    }

    public void setParentName(String parentName) {
        this.parentName = parentName;
    }

    public String getMenuName() {
        return menuName;
    }

    public void setMenuName(String menuName) {
        this.menuName = menuName;
    }

    public Integer getOrderNum() {
        return orderNum;
    }

    public void setOrderNum(Integer orderNum) {
        this.orderNum = orderNum;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getComponent() {
        return component;
    }

    public void setComponent(String component) {
        this.component = component;
    }

    public String getMenuType() {
        return menuType;
    }

    public void setMenuType(String menuType) {
        this.menuType = menuType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getPerms() {
        return perms;
    }

    public void setPerms(String perms) {
        this.perms = perms;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }
}
