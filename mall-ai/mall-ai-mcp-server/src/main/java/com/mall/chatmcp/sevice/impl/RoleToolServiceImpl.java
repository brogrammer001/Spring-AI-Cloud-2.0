package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.bo.RoleDeptBo;
import com.mall.chatmcp.bo.RoleMenuBo;
import com.mall.chatmcp.bo.SysRoleBo;
import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.system.api.RemoteDeptService;
import com.mall.system.api.RemoteMenuService;
import com.mall.system.api.RemoteRoleService;
import com.mall.system.api.domain.SysDept;
import com.mall.system.api.domain.SysMenuVo;
import com.mall.system.api.domain.SysRole;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.validation.Validator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RoleToolServiceImpl extends BaseToolServiceImpl {

    @Autowired
    private RemoteRoleService remoteRoleService;

    @Autowired
    private RemoteDeptService remoteDeptService;

    @Autowired
    private RemoteMenuService remoteMenuService;

    @Autowired
    public void setValidator(Validator validator) {
        super.setValidator(validator);
    }

    @Tool(name = "角色管理", description = "角色数据的新增、修改、删除。参数包含 operationType(add/update/delete)和角色实体。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult roleCrud(SysRoleBo roleBo) {
        AjaxResult gate = crudGate(roleBo, "角色管理", "角色", OPS_CRUD, "roleName");
        if (gate != null) {
            return gate;
        }
        return executeWithErrorHandling(() -> switch (roleBo.getOperationType().toLowerCase()) {
            case "add" -> handleRoleAdd(roleBo);
            case "update" -> handleRoleUpdate(roleBo);
            case "delete" -> handleRoleDelete(roleBo);
            default -> AjaxResult.error("不支持的操作类型：" + roleBo.getOperationType() + "，请使用：add、update、delete");
        }, "角色操作");
    }

    private AjaxResult handleRoleAdd(SysRoleBo roleBo) {
        SysRole sysRole = new SysRole();
        BeanUtils.copyProperties(roleBo, sysRole);

        if (sysRole.getStatus() == null || sysRole.getStatus().isEmpty()) {
            sysRole.setStatus("0");
        }

        R<Boolean> result = remoteRoleService.addRole(sysRole);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("新增成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleRoleUpdate(SysRoleBo roleBo) {
        TargetResolution target = resolveTargetId(roleBo, roleBo.getRoleId(), "roleName",
            "修改操作必须传入角色名称，请补充", "角色",
            () -> getRolesByConditions(roleBo), SysRole::getRoleId,
            roles -> disambiguation("查询到 " + roles.size() + " 个角色，请选择要修改的角色：",
                roleBo, roles, SysRole::getRoleName, this::roleLabel, null, "roleName", "角色名", false,
                List.of(refineField("roleName", "角色名称"), refineField("roleKey", "权限字符"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        Long roleId = target.getId();

        SysRole sysRole = new SysRole();
        BeanUtils.copyProperties(roleBo, sysRole);
        sysRole.setRoleId(roleId);

        R<Boolean> result = remoteRoleService.updateRole(sysRole);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("修改成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleRoleDelete(SysRoleBo roleBo) {
        if ("selectAll".equals(roleBo.getAction())) {
            return batchRoleCrud("delete", toRoleBoList(roleBo.getSelectedNames()), roleBo.getConfirmed());
        }
        TargetResolution target = resolveTargetId(roleBo, roleBo.getRoleId(), "roleName",
            "删除操作必须传入角色名称，请补充", "角色",
            () -> getRolesByConditions(roleBo), SysRole::getRoleId,
            roles -> disambiguation("查询到 " + roles.size() + " 个角色，请选择要删除的角色：",
                roleBo, roles, SysRole::getRoleName, this::roleLabel, null, "roleName", "角色名", true,
                List.of(refineField("roleName", "角色名称"),
                    refineField("roleKey", "权限字符"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }

        R<Boolean> result = remoteRoleService.deleteRole(target.getId());
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("删除成功") : AjaxResult.error(result.getMsg());
    }

    @Tool(name = "批量角色管理", description = "批量新增、修改、删除角色。operationType：add 新增 / update 修改 / delete 删除；roleList：角色信息列表。新增需填写角色名称、权限字符等必填信息，可填写排序、数据范围、状态、备注，未填状态默认为正常；修改需携带角色名称(roleName)或角色ID(roleId)用于定位，另可填写权限字符、排序、数据范围、状态、备注等要修改的字段；删除按角色名称(roleName)或角色ID(roleId)定位。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult batchRoleCrud(
            @ToolParam(description = "操作类型：add 新增 / update 修改 / delete 删除") String operationType,
            @ToolParam(description = "角色信息列表") List<SysRoleBo> roleList,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_CRUD);
            }
            String op = operationType.toLowerCase();
            if (!List.of("add", "update", "delete").contains(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete");
            }
            AjaxResult sizeCheck = checkBatchSize(roleList, "角色");
            if (sizeCheck != null) {
                return sizeCheck;
            }
            if ("add".equals(op)) {
                for (SysRoleBo roleBo : roleList) {
                    AjaxResult validateResult = validate(roleBo);
                    if (validateResult != null) {
                        return validateResult;
                    }
                }
            }
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("operationType", op);
                args.put("roleList", roleList.stream().map(this::toMap).toList());
                String detail = "delete".equals(op)
                    ? "：" + joinNames(roleList.stream().map(this::roleLabelOf).toList())
                    : "";
                return confirmResult("批量角色管理", op, "确认批量" + opLabel(op) + "角色",
                    "即将批量" + opLabel(op) + " " + roleList.size() + " 个角色" + detail + "，请确认是否继续。", args);
            }
            BatchResult batch = new BatchResult("成功" + opLabel(op) + "：", "以下角色" + opLabel(op) + "失败：");
            for (SysRoleBo item : roleList) {
                String label = roleLabelOf(item);
                switch (op) {
                    case "add" -> {
                        SysRole sysRole = new SysRole();
                        BeanUtils.copyProperties(item, sysRole);
                        if (sysRole.getStatus() == null || sysRole.getStatus().isEmpty()) {
                            sysRole.setStatus("0");
                        }
                        R<Boolean> result = remoteRoleService.addRole(sysRole);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "update" -> {
                        if (item.getRoleId() == null && (item.getRoleName() == null || item.getRoleName().isEmpty())) {
                            batch.addFail(label, "缺少角色名称或角色ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchRoleTarget(item, "匹配到多条记录，请携带角色ID");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }

                        SysRole sysRole = new SysRole();
                        BeanUtils.copyProperties(item, sysRole);
                        sysRole.setRoleId(target.getId());
                        R<Boolean> result = remoteRoleService.updateRole(sysRole);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "delete" -> {
                        if (item.getRoleId() == null && (item.getRoleName() == null || item.getRoleName().isEmpty())) {
                            batch.addFail(label, "缺少角色名称或角色ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchRoleTarget(item,
                            "匹配到多条记录，请使用更精确的角色名称或先查询角色ID");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        R<Boolean> result = remoteRoleService.deleteRole(target.getId());
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    default -> batch.addFail(label, "不支持的操作类型：" + op);
                }
            }
            return batch.toResult();
        }, "批量角色管理");
    }

    /**
     * 批量场景的目标解析：失败时用 response 承载「不存在/匹配多条」提示，便于逐条汇总
     */
    private TargetResolution resolveBatchRoleTarget(SysRoleBo item, String multipleMessage) {
        return resolveTargetId(item, item.getRoleId(), "roleName",
            "缺少角色名称或角色ID", "角色",
            () -> getRolesByName(item.getRoleName()), SysRole::getRoleId,
            roles -> AjaxResult.error(multipleMessage));
    }

    private String roleLabelOf(SysRoleBo roleBo) {
        return roleBo.getRoleName() != null && !roleBo.getRoleName().isEmpty()
            ? roleBo.getRoleName() : "ID=" + roleBo.getRoleId();
    }

    private List<SysRoleBo> toRoleBoList(List<String> roleNames) {
        List<SysRoleBo> list = new ArrayList<>();
        if (roleNames == null) {
            return list;
        }
        for (String roleName : roleNames) {
            SysRoleBo bo = new SysRoleBo();
            bo.setRoleName(roleName);
            list.add(bo);
        }
        return list;
    }

    @Tool(name = "分配角色数据权限", description = "为角色分配数据权限范围（部门）。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult roleDeptAuth(RoleDeptBo roleDeptBo) {
        AjaxResult validateResult = validate(roleDeptBo);
        if (validateResult != null) {
            return validateResult;
        }
        if (roleDeptBo.getDeptNames() == null || roleDeptBo.getDeptNames().length == 0) {
            return formMissing("请传入部门名称列表", roleDeptBo, "deptNames");
        }
        if (!isConfirmed(roleDeptBo)) {
            return confirmResult("分配角色数据权限", "auth", "确认角色数据权限分配",
                "即将为角色「" + roleDeptBo.getRoleName() + "」分配数据权限，请确认是否继续。", toMap(roleDeptBo));
        }
        return executeWithErrorHandling(() -> {
            Long roleId = roleDeptBo.getRoleId();
            if (roleId == null) {
                List<SysRole> roles = getRolesByName(roleDeptBo.getRoleName());
                if (roles.isEmpty()) {
                    return AjaxResult.error("角色不存在：" + roleDeptBo.getRoleName());
                }
                if (roles.size() > 1) {
                    return formSelect("查询到 " + roles.size() + " 个角色，请选择要分配数据权限的角色：",
                        roleDeptBo, roles, SysRole::getRoleId, this::roleLabel, "roleId", "角色");
                }
                roleId = roles.getFirst().getRoleId();
            }

            Long[] deptIds = new Long[roleDeptBo.getDeptNames().length];
            for (int i = 0; i < roleDeptBo.getDeptNames().length; i++) {
                String deptName = roleDeptBo.getDeptNames()[i];
                List<SysDept> deptList = getDeptsByName(deptName);
                if (deptList.isEmpty()) {
                    return AjaxResult.error("部门不存在：" + deptName);
                }
                if (deptList.size() > 1) {
                    Long selectedDeptId = matchSelectedId(deptList, roleDeptBo.getDeptId(), SysDept::getDeptId);
                    if (selectedDeptId == null) {
                        return formSelect("查询到 " + deptList.size() + " 个名称为「" + deptName + "」的部门，请选择：",
                            roleDeptBo, deptList, SysDept::getDeptId, this::deptLabel, "deptId", "部门");
                    }
                    deptIds[i] = selectedDeptId;
                } else {
                    deptIds[i] = deptList.getFirst().getDeptId();
                }
            }
            SysRole sysRole = new SysRole();
            sysRole.setRoleId(roleId);
            sysRole.setDeptIds(deptIds);
            R<Boolean> result = remoteRoleService.authDataScope(sysRole);
            return result.getCode() == 200 && result.getData() ? AjaxResult.success("角色数据权限分配成功") : AjaxResult.error(result.getMsg());
        }, "角色数据权限分配");
    }

    @Tool(name = "分配角色菜单权限", description = "为角色分配菜单权限。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult roleMenuAuth(RoleMenuBo roleMenuBo) {
        AjaxResult validateResult = validate(roleMenuBo);
        if (validateResult != null) {
            return validateResult;
        }
        if (roleMenuBo.getMenuNames() == null || roleMenuBo.getMenuNames().length == 0) {
            return formMissing("请传入菜单名称列表", roleMenuBo, "menuNames");
        }
        if (!isConfirmed(roleMenuBo)) {
            return confirmResult("分配角色菜单权限", "auth", "确认角色菜单权限分配",
                "即将为角色「" + roleMenuBo.getRoleName() + "」分配菜单权限，请确认是否继续。", toMap(roleMenuBo));
        }
        return executeWithErrorHandling(() -> {
            Long roleId = roleMenuBo.getRoleId();
            if (roleId == null) {
                List<SysRole> roles = getRolesByName(roleMenuBo.getRoleName());
                if (roles.isEmpty()) {
                    return AjaxResult.error("角色不存在：" + roleMenuBo.getRoleName());
                }
                if (roles.size() > 1) {
                    return formSelect("查询到 " + roles.size() + " 个角色，请选择要分配菜单权限的角色：",
                        roleMenuBo, roles, SysRole::getRoleId, this::roleLabel, "roleId", "角色");
                }
                roleId = roles.getFirst().getRoleId();
            }

            Long[] menuIds = new Long[roleMenuBo.getMenuNames().length];
            for (int i = 0; i < roleMenuBo.getMenuNames().length; i++) {
                String menuName = roleMenuBo.getMenuNames()[i];
                List<SysMenuVo> menuList = getMenusByName(menuName);
                if (menuList.isEmpty()) {
                    return AjaxResult.error("菜单不存在：" + menuName);
                }
                if (menuList.size() > 1) {
                    Long selectedMenuId = matchSelectedId(menuList, roleMenuBo.getMenuId(), SysMenuVo::getMenuId);
                    if (selectedMenuId == null) {
                        return formSelect("查询到 " + menuList.size() + " 个名称为「" + menuName + "」的菜单，请选择：",
                            roleMenuBo, menuList, SysMenuVo::getMenuId, this::menuLabel, "menuId", "菜单");
                    }
                    menuIds[i] = selectedMenuId;
                } else {
                    menuIds[i] = menuList.getFirst().getMenuId();
                }
            }
            SysRole sysRole = new SysRole();
            sysRole.setRoleId(roleId);
            sysRole.setMenuIds(menuIds);
            R<Boolean> result = remoteRoleService.authMenu(sysRole);
            return result.getCode() == 200 && result.getData() ? AjaxResult.success("角色菜单权限分配成功") : AjaxResult.error(result.getMsg());
        }, "角色菜单权限分配");
    }

    private List<SysRole> getRolesByName(String roleName) {
        SysRole query = new SysRole();
        query.setRoleName(roleName);
        R<List<SysRole>> result = remoteRoleService.getRoleList(query);
        if (result.getCode() == 200 && result.getData() != null) {
            return result.getData();
        }
        return List.of();
    }

    private List<SysRole> getRolesByConditions(SysRoleBo roleBo) {
        SysRole query = new SysRole();
        if (roleBo.getRoleName() != null && !roleBo.getRoleName().isEmpty()) {
            query.setRoleName(roleBo.getRoleName());
        }
        if (roleBo.getRoleKey() != null && !roleBo.getRoleKey().isEmpty()) {
            query.setRoleKey(roleBo.getRoleKey());
        }
        R<List<SysRole>> result = remoteRoleService.getRoleList(query);
        if (result.getCode() == 200 && result.getData() != null) {
            return result.getData();
        }
        return List.of();
    }

    private List<SysDept> getDeptsByName(String deptName) {
        SysDept query = new SysDept();
        query.setDeptName(deptName);
        R<List<SysDept>> result = remoteDeptService.getDeptList(query);
        if (result.getCode() == 200 && result.getData() != null) {
            return result.getData();
        }
        return List.of();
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

    private String deptLabel(SysDept d) {
        return "部门名称：" + d.getDeptName()
            + "，负责人：" + (d.getLeader() != null ? d.getLeader() : "无")
            + "，联系电话：" + (d.getPhone() != null ? d.getPhone() : "无");
    }

    private String menuLabel(SysMenuVo m) {
        return "菜单名称：" + m.getMenuName()
            + "，路由地址：" + (m.getPath() != null ? m.getPath() : "无");
    }

    private String roleLabel(SysRole r) {
        return "角色名称：" + r.getRoleName()
            + "，权限字符：" + r.getRoleKey()
            + "，状态：" + ("0".equals(r.getStatus()) ? "正常" : "停用");
    }
}
