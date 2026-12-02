package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.bo.SysDeptBo;
import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.system.api.RemoteDeptService;
import com.mall.system.api.domain.SysDept;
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
public class DeptToolServiceImpl extends BaseToolServiceImpl {

    @Autowired
    private RemoteDeptService remoteDeptService;

    @Autowired
    public void setValidator(Validator validator) {
        super.setValidator(validator);
    }

    @Tool(name = "部门管理", description = "部门数据的新增、修改、删除。参数包含 operationType(add/update/delete)和部门实体。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult deptCrud(SysDeptBo deptBo) {
        AjaxResult gate = crudGate(deptBo, "部门管理", "部门", OPS_CRUD, "deptName");
        if (gate != null) {
            return gate;
        }
        return executeWithErrorHandling(() -> switch (deptBo.getOperationType().toLowerCase()) {
            case "add" -> handleDeptAdd(deptBo);
            case "update" -> handleDeptUpdate(deptBo);
            case "delete" -> handleDeptDelete(deptBo);
            default -> AjaxResult.error("不支持的操作类型：" + deptBo.getOperationType() + "，请使用：add、update、delete");
        }, "部门操作");
    }

    private AjaxResult handleDeptAdd(SysDeptBo deptBo) {
        SysDept sysDept = new SysDept();
        BeanUtils.copyProperties(deptBo, sysDept);

        if (deptBo.getParentId() != null) {
            sysDept.setParentId(deptBo.getParentId());
        } else if (deptBo.getParentName() != null && !deptBo.getParentName().isEmpty()) {
            List<SysDept> parentDepts = getDeptsByName(deptBo.getParentName());
            if (parentDepts.isEmpty()) {
                return AjaxResult.error("父部门不存在：" + deptBo.getParentName());
            }
            if (parentDepts.size() > 1) {
                return formSelect("查询到 " + parentDepts.size() + " 个父部门，请选择作为上级的部门：",
                    deptBo, parentDepts, SysDept::getDeptId, this::deptLabel, "parentId", "父部门");
            }
            sysDept.setParentId(parentDepts.getFirst().getDeptId());
        } else {
            sysDept.setParentId(0L);
        }

        sysDept.setStatus("0");

        R<Boolean> result = remoteDeptService.addDept(sysDept);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("新增成功") : AjaxResult.error(result.getMsg());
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

    private List<SysDept> getDeptsByConditions(SysDeptBo deptBo) {
        SysDept query = new SysDept();
        if (deptBo.getDeptName() != null && !deptBo.getDeptName().isEmpty()) {
            query.setDeptName(deptBo.getDeptName());
        }
        if (deptBo.getLeader() != null && !deptBo.getLeader().isEmpty()) {
            query.setLeader(deptBo.getLeader());
        }
        if (deptBo.getPhone() != null && !deptBo.getPhone().isEmpty()) {
            query.setPhone(deptBo.getPhone());
        }
        R<List<SysDept>> result = remoteDeptService.getDeptList(query);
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

    private String buildMultipleDeptMessage(String prefix, List<SysDept> depts) {
        StringBuilder sb = new StringBuilder(prefix);
        for (SysDept d : depts) {
            sb.append("部门名称：").append(d.getDeptName())
              .append("，负责人：").append(d.getLeader() != null ? d.getLeader() : "无")
              .append("，联系电话：").append(d.getPhone() != null ? d.getPhone() : "无").append("\n");
        }
        return sb.toString();
    }

    private AjaxResult handleDeptUpdate(SysDeptBo deptBo) {
        TargetResolution target = resolveTargetId(deptBo, deptBo.getDeptId(), "deptName",
            "修改操作必须传入部门名称，请补充", "部门",
            () -> getDeptsByConditions(deptBo), SysDept::getDeptId,
            depts -> disambiguation("查询到 " + depts.size() + " 个部门，请选择要修改的部门：",
                deptBo, depts, SysDept::getDeptName, this::deptLabel, null, "deptName", "部门名称", false,
                List.of(refineField("deptName", "部门名称"), refineField("parentName", "上级部门"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        Long deptId = target.getId();

        SysDept sysDept = new SysDept();
        BeanUtils.copyProperties(deptBo, sysDept);
        sysDept.setDeptId(deptId);

        if (deptBo.getParentId() != null) {
            sysDept.setParentId(deptBo.getParentId());
        } else if (deptBo.getParentName() != null && !deptBo.getParentName().isEmpty()) {
            List<SysDept> parentDepts = getDeptsByName(deptBo.getParentName());
            if (parentDepts.isEmpty()) {
                return AjaxResult.error("父部门不存在：" + deptBo.getParentName());
            }
            if (parentDepts.size() > 1) {
                return formSelect("查询到 " + parentDepts.size() + " 个父部门，请选择作为上级的部门：",
                    deptBo, parentDepts, SysDept::getDeptId, this::deptLabel, "parentId", "父部门");
            }
            sysDept.setParentId(parentDepts.getFirst().getDeptId());
        }

        R<Boolean> result = remoteDeptService.updateDept(sysDept);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("修改成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleDeptDelete(SysDeptBo deptBo) {
        if ("selectAll".equals(deptBo.getAction())) {
            return batchDeptCrud("delete", toDeptBoList(deptBo.getSelectedNames()), deptBo.getConfirmed());
        }
        TargetResolution target = resolveTargetId(deptBo, deptBo.getDeptId(), "deptName",
            "删除操作必须传入部门名称，请补充", "部门",
            () -> getDeptsByConditions(deptBo), SysDept::getDeptId,
            depts -> disambiguation("查询到 " + depts.size() + " 个部门，请选择要删除的部门：",
                deptBo, depts, SysDept::getDeptName, this::deptLabel, null, "deptName", "部门名称", true,
                List.of(refineField("deptName", "部门名称"),
                    refineField("parentName", "上级部门"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }

        R<Boolean> result = remoteDeptService.deleteDept(target.getId());
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("删除成功") : AjaxResult.error(result.getMsg());
    }

    @Tool(name = "批量部门管理", description = "批量新增、修改、删除部门。operationType：add 新增 / update 修改 / delete 删除；deptList：部门信息列表。新增需填写部门名称，可填写父部门名称、负责人、联系电话、排序等，未填父部门时挂到根部门；修改需携带部门名称(deptName)或部门ID(deptId)用于定位，另可填写父部门名称、负责人、联系电话、排序、状态、备注等要修改的字段；删除按部门名称(deptName)或部门ID(deptId)定位。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult batchDeptCrud(
            @ToolParam(description = "操作类型：add 新增 / update 修改 / delete 删除") String operationType,
            @ToolParam(description = "部门信息列表") List<SysDeptBo> deptList,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_CRUD);
            }
            String op = operationType.toLowerCase();
            if (!List.of("add", "update", "delete").contains(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete");
            }
            AjaxResult sizeCheck = checkBatchSize(deptList, "部门");
            if (sizeCheck != null) {
                return sizeCheck;
            }
            if ("add".equals(op)) {
                for (SysDeptBo deptBo : deptList) {
                    AjaxResult validateResult = validate(deptBo);
                    if (validateResult != null) {
                        return validateResult;
                    }
                }
            }
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("operationType", op);
                args.put("deptList", deptList.stream().map(this::toMap).toList());
                String detail = "delete".equals(op)
                    ? "：" + joinNames(deptList.stream().map(this::deptLabelOf).toList())
                    : "";
                return confirmResult("批量部门管理", op, "确认批量" + opLabel(op) + "部门",
                    "即将批量" + opLabel(op) + " " + deptList.size() + " 个部门" + detail + "，请确认是否继续。", args);
            }
            BatchResult batch = new BatchResult("成功" + opLabel(op) + "：", "以下部门" + opLabel(op) + "失败：");
            for (SysDeptBo item : deptList) {
                String label = deptLabelOf(item);
                switch (op) {
                    case "add" -> {
                        SysDept sysDept = new SysDept();
                        BeanUtils.copyProperties(item, sysDept);

                        Long parentId = item.getParentId();
                        if (parentId == null && item.getParentName() != null && !item.getParentName().isEmpty()) {
                            List<SysDept> parentDepts = getDeptsByName(item.getParentName());
                            if (parentDepts.isEmpty()) {
                                batch.addFail(label, "父部门不存在：" + item.getParentName());
                                continue;
                            }
                            if (parentDepts.size() > 1) {
                                batch.addFail(label, "父部门名称匹配到多条记录，请携带父部门ID");
                                continue;
                            }
                            parentId = parentDepts.getFirst().getDeptId();
                        }
                        sysDept.setParentId(parentId == null ? 0L : parentId);
                        sysDept.setStatus("0");

                        R<Boolean> result = remoteDeptService.addDept(sysDept);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "update" -> {
                        if (item.getDeptId() == null && (item.getDeptName() == null || item.getDeptName().isEmpty())) {
                            batch.addFail(label, "缺少部门名称或部门ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchDeptTarget(item, "匹配到多条记录，请携带部门ID");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }

                        SysDept sysDept = new SysDept();
                        BeanUtils.copyProperties(item, sysDept);
                        sysDept.setDeptId(target.getId());

                        Long parentId = item.getParentId();
                        if (parentId == null && item.getParentName() != null && !item.getParentName().isEmpty()) {
                            List<SysDept> parentDepts = getDeptsByName(item.getParentName());
                            if (parentDepts.isEmpty()) {
                                batch.addFail(label, "父部门不存在：" + item.getParentName());
                                continue;
                            }
                            if (parentDepts.size() > 1) {
                                batch.addFail(label, "父部门名称匹配到多条记录，请携带父部门ID");
                                continue;
                            }
                            parentId = parentDepts.getFirst().getDeptId();
                        }
                        if (parentId != null) {
                            sysDept.setParentId(parentId);
                        }

                        R<Boolean> result = remoteDeptService.updateDept(sysDept);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "delete" -> {
                        if (item.getDeptId() == null && (item.getDeptName() == null || item.getDeptName().isEmpty())) {
                            batch.addFail(label, "缺少部门名称或部门ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchDeptTarget(item,
                            "匹配到多条记录，请使用更精确的部门名称或先查询部门ID");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        R<Boolean> result = remoteDeptService.deleteDept(target.getId());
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
        }, "批量部门管理");
    }

    /**
     * 批量场景的目标解析：失败时用 response 承载「不存在/匹配多条」提示，便于逐条汇总
     */
    private TargetResolution resolveBatchDeptTarget(SysDeptBo item, String multipleMessage) {
        return resolveTargetId(item, item.getDeptId(), "deptName",
            "缺少部门名称或部门ID", "部门",
            () -> getDeptsByName(item.getDeptName()), SysDept::getDeptId,
            depts -> AjaxResult.error(multipleMessage));
    }

    private String deptLabelOf(SysDeptBo deptBo) {
        return deptBo.getDeptName() != null && !deptBo.getDeptName().isEmpty()
            ? deptBo.getDeptName() : "ID=" + deptBo.getDeptId();
    }

    private List<SysDeptBo> toDeptBoList(List<String> deptNames) {
        List<SysDeptBo> list = new ArrayList<>();
        if (deptNames == null) {
            return list;
        }
        for (String deptName : deptNames) {
            SysDeptBo bo = new SysDeptBo();
            bo.setDeptName(deptName);
            list.add(bo);
        }
        return list;
    }
}
