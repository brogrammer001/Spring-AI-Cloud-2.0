package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.bo.SysMenuBo;
import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.system.api.RemoteMenuService;
import com.mall.system.api.domain.SysMenu;
import com.mall.system.api.domain.SysMenuVo;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.validation.Validator;

import java.util.List;

@Service
public class MenuToolServiceImpl extends BaseToolServiceImpl {

    @Autowired
    private RemoteMenuService remoteMenuService;

    @Autowired
    public void setValidator(Validator validator) {
        super.setValidator(validator);
    }

    @Tool(name = "菜单管理", description = "菜单数据的新增、修改、删除。参数包含 operationType(add/update/delete)和菜单实体。菜单类型 M=目录 C=菜单 F=按钮；存在子菜单或已分配角色的菜单不允许删除。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult menuCrud(SysMenuBo menuBo) {
        AjaxResult gate = crudGate(menuBo, "菜单管理", "菜单", OPS_CRUD, "menuName");
        if (gate != null) {
            return gate;
        }
        return executeWithErrorHandling(() -> switch (menuBo.getOperationType().toLowerCase()) {
            case "add" -> handleMenuAdd(menuBo);
            case "update" -> handleMenuUpdate(menuBo);
            case "delete" -> handleMenuDelete(menuBo);
            default -> AjaxResult.error("不支持的操作类型：" + menuBo.getOperationType() + "，请使用：add、update、delete");
        }, "菜单操作");
    }

    private AjaxResult handleMenuAdd(SysMenuBo menuBo) {
        SysMenu sysMenu = new SysMenu();
        BeanUtils.copyProperties(menuBo, sysMenu);

        AjaxResult parentResult = resolveParent(menuBo, sysMenu);
        if (parentResult != null) {
            return parentResult;
        }

        if (sysMenu.getMenuType() == null || sysMenu.getMenuType().isEmpty()) {
            sysMenu.setMenuType("C");
        }
        if (sysMenu.getStatus() == null || sysMenu.getStatus().isEmpty()) {
            sysMenu.setStatus("0");
        }

        R<Boolean> result = remoteMenuService.addMenu(sysMenu);
        return result.getCode() == 200 && Boolean.TRUE.equals(result.getData()) ? AjaxResult.success("新增成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleMenuUpdate(SysMenuBo menuBo) {
        Object resolved = resolveMenuId(menuBo, "修改");
        if (resolved instanceof AjaxResult error) {
            return error;
        }
        Long resolvedId = (Long) resolved;

        SysMenu sysMenu = new SysMenu();
        BeanUtils.copyProperties(menuBo, sysMenu);
        sysMenu.setMenuId(resolvedId);

        AjaxResult parentResult = resolveParent(menuBo, sysMenu);
        if (parentResult != null) {
            return parentResult;
        }

        R<Boolean> result = remoteMenuService.updateMenu(sysMenu);
        return result.getCode() == 200 && Boolean.TRUE.equals(result.getData()) ? AjaxResult.success("修改成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleMenuDelete(SysMenuBo menuBo) {
        Object resolved = resolveMenuId(menuBo, "删除");
        if (resolved instanceof AjaxResult error) {
            return error;
        }
        R<Boolean> result = remoteMenuService.deleteMenu((Long) resolved);
        return result.getCode() == 200 && Boolean.TRUE.equals(result.getData()) ? AjaxResult.success("删除成功") : AjaxResult.error(result.getMsg());
    }

    /** 解析目标菜单ID：优先 menuId，否则按名称查询，多条时返回单选表单 */
    private Object resolveMenuId(SysMenuBo menuBo, String op) {
        if (menuBo.getMenuId() != null) {
            return menuBo.getMenuId();
        }
        if (menuBo.getMenuName() == null || menuBo.getMenuName().isEmpty()) {
            return formMissing(op + "操作必须传入菜单名称，请补充", menuBo, "menuName");
        }
        List<SysMenuVo> menus = getMenusByName(menuBo.getMenuName());
        if (menus.isEmpty()) {
            return AjaxResult.error("菜单不存在：" + menuBo.getMenuName());
        }
        if (menus.size() > 1) {
            return disambiguation("查询到 " + menus.size() + " 个菜单，请选择要" + op + "的菜单：",
                menuBo, menus, SysMenuVo::getMenuName, this::menuLabel, null, "menuName", "菜单名称", false,
                List.of(refineField("menuName", "菜单名称")));
        }
        return menus.getFirst().getMenuId();
    }

    /** 解析父菜单：parentId 优先，其次 parentName（歧义时单选），都为空时挂到顶级 */
    private AjaxResult resolveParent(SysMenuBo menuBo, SysMenu sysMenu) {
        if (menuBo.getParentId() != null) {
            sysMenu.setParentId(menuBo.getParentId());
            return null;
        }
        if (menuBo.getParentName() == null || menuBo.getParentName().isEmpty()) {
            if (sysMenu.getParentId() == null) {
                sysMenu.setParentId(0L);
            }
            return null;
        }
        List<SysMenuVo> parentMenus = getMenusByName(menuBo.getParentName());
        if (parentMenus.isEmpty()) {
            return AjaxResult.error("父菜单不存在：" + menuBo.getParentName());
        }
        if (parentMenus.size() > 1) {
            return formSelect("查询到 " + parentMenus.size() + " 个父菜单，请选择作为上级的菜单：",
                menuBo, parentMenus, SysMenuVo::getMenuId, this::menuLabel, "parentId", "父菜单");
        }
        sysMenu.setParentId(parentMenus.getFirst().getMenuId());
        return null;
    }

    private List<SysMenuVo> getMenusByName(String menuName) {
        SysMenuVo query = new SysMenuVo();
        query.setMenuName(menuName);
        R<List<SysMenuVo>> result = remoteMenuService.getMenuByParam(query);
        if (result.getCode() == 200 && result.getData() != null) {
            return result.getData();
        }
        return List.of();
    }

    private String menuLabel(SysMenuVo m) {
        return "菜单名称：" + m.getMenuName()
            + "，类型：" + (m.getMenuType() != null ? m.getMenuType() : "无")
            + "，路由地址：" + (m.getPath() != null ? m.getPath() : "无");
    }
}
