package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.bo.SysConfigBo;
import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.system.api.RemoteConfigService;
import com.mall.system.api.domain.SysConfig;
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
public class ConfigToolServiceImpl extends BaseToolServiceImpl {

    @Autowired
    private RemoteConfigService remoteConfigService;

    @Autowired
    public void setValidator(Validator validator) {
        super.setValidator(validator);
    }

    @Tool(name = "参数配置管理", description = "系统参数配置的新增、修改、删除。参数包含 operationType(add/update/delete)和参数配置实体。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult configCrud(SysConfigBo configBo) {
        AjaxResult gate = crudGate(configBo, "参数配置管理", "参数配置", OPS_CRUD, "configName");
        if (gate != null) {
            return gate;
        }
        return executeWithErrorHandling(() -> switch (configBo.getOperationType().toLowerCase()) {
            case "add" -> handleConfigAdd(configBo);
            case "update" -> handleConfigUpdate(configBo);
            case "delete" -> handleConfigDelete(configBo);
            default -> AjaxResult.error("不支持的操作类型：" + configBo.getOperationType() + "，请使用：add、update、delete");
        }, "参数配置操作");
    }

    private AjaxResult handleConfigAdd(SysConfigBo configBo) {
        SysConfig sysConfig = new SysConfig();
        BeanUtils.copyProperties(configBo, sysConfig);
        if (sysConfig.getConfigType() == null || sysConfig.getConfigType().isEmpty()) {
            sysConfig.setConfigType("N");
        }
        R<Boolean> result = remoteConfigService.addConfig(sysConfig);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("新增成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleConfigUpdate(SysConfigBo configBo) {
        TargetResolution target = resolveTargetId(configBo, configBo.getConfigId(), "configName",
            "修改操作必须传入参数键名，请补充", "参数配置",
            () -> getConfigsByConditions(configBo), SysConfig::getConfigId,
            configs -> disambiguation("查询到 " + configs.size() + " 个参数配置，请选择要修改的配置：",
                configBo, configs, SysConfig::getConfigName,
                c -> "参数名称：" + c.getConfigName() + "，键名：" + c.getConfigKey() + "，键值：" + c.getConfigValue(),
                null, "configName", "参数名称", false,
                List.of(refineField("configName", "参数名称"), refineField("configKey", "参数键名"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        SysConfig sysConfig = new SysConfig();
        BeanUtils.copyProperties(configBo, sysConfig);
        sysConfig.setConfigId(target.getId());
        R<Boolean> result = remoteConfigService.updateConfig(sysConfig);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("修改成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleConfigDelete(SysConfigBo configBo) {
        if ("selectAll".equals(configBo.getAction())) {
            return batchConfigCrud("delete", toConfigBoList(configBo.getSelectedNames()), configBo.getConfirmed());
        }
        TargetResolution target = resolveTargetId(configBo, configBo.getConfigId(), "configName",
            "删除操作必须传入参数键名，请补充", "参数配置",
            () -> getConfigsByConditions(configBo), SysConfig::getConfigId,
            configs -> disambiguation("查询到 " + configs.size() + " 个参数配置，请选择要删除的配置：",
                configBo, configs, SysConfig::getConfigName,
                c -> "参数名称：" + c.getConfigName() + "，键名：" + c.getConfigKey() + "，键值：" + c.getConfigValue(),
                null, "configName", "参数名称", true,
                List.of(refineField("configName", "参数名称"),
                    refineField("configKey", "参数键名"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        R<Boolean> result = remoteConfigService.deleteConfig(target.getId());
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("删除成功") : AjaxResult.error(result.getMsg());
    }

    private List<SysConfig> getConfigsByConditions(SysConfigBo configBo) {
        SysConfig query = new SysConfig();
        if (configBo.getConfigName() != null && !configBo.getConfigName().isEmpty()) {
            query.setConfigName(configBo.getConfigName());
        }
        R<List<SysConfig>> result = remoteConfigService.getConfigList(query);
        if (result.getCode() == 200 && result.getData() != null) {
            return result.getData();
        }
        return List.of();
    }

    @Tool(name = "批量参数配置管理", description = "批量新增、修改、删除参数配置。operationType：add 新增 / update 修改 / delete 删除；configList：参数配置列表。新增需填参数名称、参数键名、参数键值等必填信息，可填写系统内置、备注，未填系统内置默认否；修改需携带参数名称(configName)或配置ID(configId)用于定位，可填写参数键名、键值、系统内置、备注；删除按参数名称或配置ID定位。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult batchConfigCrud(
            @ToolParam(description = "操作类型：add 新增 / update 修改 / delete 删除") String operationType,
            @ToolParam(description = "参数配置信息列表") List<SysConfigBo> configList,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_CRUD);
            }
            String op = operationType.toLowerCase();
            if (!List.of("add", "update", "delete").contains(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete");
            }
            AjaxResult sizeCheck = checkBatchSize(configList, "参数配置");
            if (sizeCheck != null) {
                return sizeCheck;
            }
            if ("add".equals(op)) {
                for (SysConfigBo item : configList) {
                    AjaxResult validateResult = validate(item);
                    if (validateResult != null) {
                        return validateResult;
                    }
                }
            }
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("operationType", op);
                args.put("configList", configList.stream().map(this::toMap).toList());
                String detail = "delete".equals(op)
                    ? "：" + joinNames(configList.stream().map(this::configLabelOf).toList())
                    : "";
                return confirmResult("批量参数配置管理", op, "确认批量" + opLabel(op) + "参数配置",
                    "即将批量" + opLabel(op) + " " + configList.size() + " 个参数配置" + detail + "，请确认是否继续。", args);
            }
            BatchResult batch = new BatchResult("成功" + opLabel(op) + "：", "以下参数配置" + opLabel(op) + "失败：");
            for (SysConfigBo item : configList) {
                String label = configLabelOf(item);
                switch (op) {
                    case "add" -> {
                        SysConfig sysConfig = new SysConfig();
                        BeanUtils.copyProperties(item, sysConfig);
                        if (sysConfig.getConfigType() == null || sysConfig.getConfigType().isEmpty()) {
                            sysConfig.setConfigType("N");
                        }
                        R<Boolean> result = remoteConfigService.addConfig(sysConfig);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "update" -> {
                        if (item.getConfigId() == null && (item.getConfigName() == null || item.getConfigName().isEmpty())) {
                            batch.addFail(label, "缺少参数名称或配置ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchTarget(item, "匹配到多条记录，请携带配置ID");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        SysConfig sysConfig = new SysConfig();
                        BeanUtils.copyProperties(item, sysConfig);
                        sysConfig.setConfigId(target.getId());
                        R<Boolean> result = remoteConfigService.updateConfig(sysConfig);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "delete" -> {
                        if (item.getConfigId() == null && (item.getConfigName() == null || item.getConfigName().isEmpty())) {
                            batch.addFail(label, "缺少参数名称或配置ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchTarget(item,
                            "匹配到多条记录，请使用更精确的参数名称或先查询配置ID");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        R<Boolean> result = remoteConfigService.deleteConfig(target.getId());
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
        }, "批量参数配置管理");
    }

    /**
     * 批量场景的目标解析：失败时用 response 承载「不存在/匹配多条」提示，便于逐条汇总
     */
    private TargetResolution resolveBatchTarget(SysConfigBo item, String multipleMessage) {
        return resolveTargetId(item, item.getConfigId(), "configName",
            "缺少参数名称或配置ID", "参数配置",
            () -> getConfigsByConditions(item), SysConfig::getConfigId,
            configs -> AjaxResult.error(multipleMessage));
    }

    private String configLabelOf(SysConfigBo configBo) {
        return configBo.getConfigName() != null && !configBo.getConfigName().isEmpty()
            ? configBo.getConfigName() : "ID=" + configBo.getConfigId();
    }

    private List<SysConfigBo> toConfigBoList(List<String> configNames) {
        List<SysConfigBo> list = new ArrayList<>();
        if (configNames == null) {
            return list;
        }
        for (String configName : configNames) {
            SysConfigBo bo = new SysConfigBo();
            bo.setConfigName(configName);
            list.add(bo);
        }
        return list;
    }
}
