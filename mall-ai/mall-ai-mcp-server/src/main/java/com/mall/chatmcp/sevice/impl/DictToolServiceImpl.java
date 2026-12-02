package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.bo.SysDictDataBo;
import com.mall.chatmcp.bo.SysDictTypeBo;
import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.system.api.RemoteDictService;
import com.mall.system.api.domain.SysDictData;
import com.mall.system.api.domain.SysDictType;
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
public class DictToolServiceImpl extends BaseToolServiceImpl {

    @Autowired
    private RemoteDictService remoteDictService;

    @Autowired
    public void setValidator(Validator validator) {
        super.setValidator(validator);
    }

    @Tool(name = "字典类型管理", description = "字典类型的新增、修改、删除。参数包含 operationType(add/update/delete)和字典类型实体。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult dictTypeCrud(SysDictTypeBo dictTypeBo) {
        AjaxResult gate = crudGate(dictTypeBo, "字典类型管理", "字典类型", OPS_CRUD, "dictType");
        if (gate != null) {
            return gate;
        }
        return executeWithErrorHandling(() -> switch (dictTypeBo.getOperationType().toLowerCase()) {
            case "add" -> handleDictTypeAdd(dictTypeBo);
            case "update" -> handleDictTypeUpdate(dictTypeBo);
            case "delete" -> handleDictTypeDelete(dictTypeBo);
            default -> AjaxResult.error("不支持的操作类型：" + dictTypeBo.getOperationType() + "，请使用：add、update、delete");
        }, "字典类型操作");
    }


    @Tool(name = "字典数据管理", description = "字典数据的新增、修改、删除。参数包含 operationType(add/update/delete)和字典数据实体。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult dictDataCrud(SysDictDataBo dictDataBo) {
        AjaxResult gate = crudGate(dictDataBo, "字典数据管理", "字典数据", OPS_CRUD, "dictType", "dictLabel");
        if (gate != null) {
            return gate;
        }
        return executeWithErrorHandling(() -> switch (dictDataBo.getOperationType().toLowerCase()) {
            case "add" -> handleDictDataAdd(dictDataBo);
            case "update" -> handleDictDataUpdate(dictDataBo);
            case "delete" -> handleDictDataDelete(dictDataBo);
            default -> AjaxResult.error("不支持的操作类型：" + dictDataBo.getOperationType() + "，请使用：add、update、delete");
        }, "字典数据操作");
    }

    private AjaxResult handleDictTypeAdd(SysDictTypeBo dictTypeBo) {
        SysDictType sysDictType = new SysDictType();
        BeanUtils.copyProperties(dictTypeBo, sysDictType);
        if (sysDictType.getStatus() == null || sysDictType.getStatus().isEmpty()) {
            sysDictType.setStatus("0");
        }
        R<Boolean> result = remoteDictService.addDictType(sysDictType);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("新增成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleDictTypeUpdate(SysDictTypeBo dictTypeBo) {
        TargetResolution target = resolveTargetId(dictTypeBo, dictTypeBo.getDictId(), "dictType",
            "修改操作必须传入字典类型编码，请补充", "字典类型",
            () -> getDictTypesByConditions(dictTypeBo), SysDictType::getDictId,
            dictTypes -> disambiguation("查询到 " + dictTypes.size() + " 个字典类型，请选择要修改的字典类型：",
                dictTypeBo, dictTypes, SysDictType::getDictType, this::dictTypeLabel, null, "dictType", "字典类型编码", false,
                List.of(refineField("dictName", "字典名称"), refineField("dictType", "字典类型编码"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        SysDictType sysDictType = new SysDictType();
        BeanUtils.copyProperties(dictTypeBo, sysDictType);
        sysDictType.setDictId(target.getId());
        R<Boolean> result = remoteDictService.updateDictType(sysDictType);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("修改成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleDictTypeDelete(SysDictTypeBo dictTypeBo) {
        if ("selectAll".equals(dictTypeBo.getAction())) {
            return batchDictTypeCrud("delete", toDictTypeBoList(dictTypeBo.getSelectedNames()), dictTypeBo.getConfirmed());
        }
        TargetResolution target = resolveTargetId(dictTypeBo, dictTypeBo.getDictId(), "dictType",
            "删除操作必须传入字典类型编码，请补充", "字典类型",
            () -> getDictTypesByConditions(dictTypeBo), SysDictType::getDictId,
            dictTypes -> disambiguation("查询到 " + dictTypes.size() + " 个字典类型，请选择要删除的字典类型：",
                dictTypeBo, dictTypes, SysDictType::getDictType, this::dictTypeLabel, null, "dictType", "字典类型编码", true,
                List.of(refineField("dictName", "字典名称"),
                    refineField("dictType", "字典类型编码"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        R<Boolean> result = remoteDictService.deleteDictType(target.getId());
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("删除成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleDictDataAdd(SysDictDataBo dictDataBo) {
        SysDictData sysDictData = new SysDictData();
        BeanUtils.copyProperties(dictDataBo, sysDictData);
        if (sysDictData.getStatus() == null || sysDictData.getStatus().isEmpty()) {
            sysDictData.setStatus("0");
        }
        if (sysDictData.getDictSort() == null) {
            sysDictData.setDictSort(0L);
        }
        R<Boolean> result = remoteDictService.addDictData(sysDictData);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("新增成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleDictDataUpdate(SysDictDataBo dictDataBo) {
        if (dictDataBo.getDictCode() == null
            && (dictDataBo.getDictType() == null || dictDataBo.getDictType().isEmpty())) {
            return formMissing("修改操作必须传入字典类型编码，请补充", dictDataBo, "dictType");
        }
        TargetResolution target = resolveTargetId(dictDataBo, dictDataBo.getDictCode(), "dictLabel",
            "修改操作必须传入字典标签，请补充", "字典数据",
            () -> getDictDatasByConditions(dictDataBo), SysDictData::getDictCode,
            dictDatas -> disambiguation("查询到 " + dictDatas.size() + " 条字典数据，请选择要修改的字典数据：",
                dictDataBo, dictDatas, SysDictData::getDictCode, this::dictDataLabel, null, "dictCode", "字典编码", false,
                List.of(refineField("dictLabel", "字典标签"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        SysDictData sysDictData = new SysDictData();
        BeanUtils.copyProperties(dictDataBo, sysDictData);
        sysDictData.setDictCode(target.getId());
        R<Boolean> result = remoteDictService.updateDictData(sysDictData);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("修改成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleDictDataDelete(SysDictDataBo dictDataBo) {
        if (dictDataBo.getDictCode() == null
            && (dictDataBo.getDictType() == null || dictDataBo.getDictType().isEmpty())) {
            return formMissing("删除操作必须传入字典类型编码，请补充", dictDataBo, "dictType");
        }
        TargetResolution target = resolveTargetId(dictDataBo, dictDataBo.getDictCode(), "dictLabel",
            "删除操作必须传入字典标签，请补充", "字典数据",
            () -> getDictDatasByConditions(dictDataBo), SysDictData::getDictCode,
            dictDatas -> disambiguation("查询到 " + dictDatas.size() + " 条字典数据，请选择要删除的字典数据：",
                dictDataBo, dictDatas, SysDictData::getDictCode, this::dictDataLabel, null, "dictCode", "字典编码", false,
                List.of(refineField("dictLabel", "字典标签"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        R<Boolean> result = remoteDictService.deleteDictData(target.getId());
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("删除成功") : AjaxResult.error(result.getMsg());
    }

    private List<SysDictType> getDictTypesByConditions(SysDictTypeBo dictTypeBo) {
        SysDictType query = new SysDictType();
        if (dictTypeBo.getDictType() != null && !dictTypeBo.getDictType().isEmpty()) {
            query.setDictType(dictTypeBo.getDictType());
        }
        if (dictTypeBo.getDictName() != null && !dictTypeBo.getDictName().isEmpty()) {
            query.setDictName(dictTypeBo.getDictName());
        }
        R<List<SysDictType>> result = remoteDictService.getDictTypeList(query);
        if (result.getCode() == 200 && result.getData() != null) {
            return result.getData();
        }
        return List.of();
    }

    private List<SysDictData> getDictDatasByConditions(SysDictDataBo dictDataBo) {
        SysDictData query = new SysDictData();
        if (dictDataBo.getDictType() != null && !dictDataBo.getDictType().isEmpty()) {
            query.setDictType(dictDataBo.getDictType());
        }
        if (dictDataBo.getDictLabel() != null && !dictDataBo.getDictLabel().isEmpty()) {
            query.setDictLabel(dictDataBo.getDictLabel());
        }
        if (dictDataBo.getDictValue() != null && !dictDataBo.getDictValue().isEmpty()) {
            query.setDictValue(dictDataBo.getDictValue());
        }
        R<List<SysDictData>> result = remoteDictService.getDictDataList(query);
        if (result.getCode() == 200 && result.getData() != null) {
            return result.getData();
        }
        return List.of();
    }

    private String dictTypeLabel(SysDictType d) {
        return "字典名称：" + d.getDictName()
            + "，字典类型：" + d.getDictType()
            + "，状态：" + ("0".equals(d.getStatus()) ? "正常" : "停用");
    }

    private String dictDataLabel(SysDictData d) {
        return "标签：" + d.getDictLabel()
            + "，值：" + d.getDictValue()
            + "，类型：" + d.getDictType();
    }

    private String formatDictTypeList(List<SysDictType> dictTypes) {
        StringBuilder sb = new StringBuilder();
        for (SysDictType d : dictTypes) {
            sb.append("\n- 字典名称：").append(d.getDictName())
              .append("，字典类型：").append(d.getDictType())
              .append("，状态：").append("0".equals(d.getStatus()) ? "正常" : "停用");
        }
        return sb.toString();
    }

    private String formatDictDataList(List<SysDictData> dictDatas) {
        StringBuilder sb = new StringBuilder();
        for (SysDictData d : dictDatas) {
            sb.append("\n- 标签：").append(d.getDictLabel())
              .append("，值：").append(d.getDictValue())
              .append("，类型：").append(d.getDictType());
        }
        return sb.toString();
    }

    @Tool(name = "批量字典类型管理", description = "批量新增、修改、删除字典类型。operationType：add 新增 / update 修改 / delete 删除；dictTypeList：字典类型列表。新增需填字典名称、字典类型编码等必填信息，可填写状态、备注，未填状态默认为正常；修改需携带字典类型编码(dictType)或字典ID(dictId)用于定位，可填写字典名称、状态、备注；删除按字典类型编码或字典ID定位。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult batchDictTypeCrud(
            @ToolParam(description = "操作类型：add 新增 / update 修改 / delete 删除") String operationType,
            @ToolParam(description = "字典类型信息列表") List<SysDictTypeBo> dictTypeList,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_CRUD);
            }
            String op = operationType.toLowerCase();
            if (!List.of("add", "update", "delete").contains(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete");
            }
            AjaxResult sizeCheck = checkBatchSize(dictTypeList, "字典类型");
            if (sizeCheck != null) {
                return sizeCheck;
            }
            if ("add".equals(op)) {
                for (SysDictTypeBo item : dictTypeList) {
                    AjaxResult validateResult = validate(item);
                    if (validateResult != null) {
                        return validateResult;
                    }
                }
            }
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("operationType", op);
                args.put("dictTypeList", dictTypeList.stream().map(this::toMap).toList());
                String detail = "delete".equals(op)
                    ? "：" + joinNames(dictTypeList.stream().map(this::dictTypeLabelOf).toList())
                    : "";
                return confirmResult("批量字典类型管理", op, "确认批量" + opLabel(op) + "字典类型",
                    "即将批量" + opLabel(op) + " " + dictTypeList.size() + " 个字典类型" + detail + "，请确认是否继续。", args);
            }
            BatchResult batch = new BatchResult("成功" + opLabel(op) + "：", "以下字典类型" + opLabel(op) + "失败：");
            for (SysDictTypeBo item : dictTypeList) {
                String label = dictTypeLabelOf(item);
                switch (op) {
                    case "add" -> {
                        SysDictType sysDictType = new SysDictType();
                        BeanUtils.copyProperties(item, sysDictType);
                        if (sysDictType.getStatus() == null || sysDictType.getStatus().isEmpty()) {
                            sysDictType.setStatus("0");
                        }
                        R<Boolean> result = remoteDictService.addDictType(sysDictType);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "update" -> {
                        if (item.getDictId() == null && (item.getDictType() == null || item.getDictType().isEmpty())) {
                            batch.addFail(label, "缺少字典类型编码或字典ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchTarget(item, "匹配到多条记录，请携带字典ID");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        SysDictType sysDictType = new SysDictType();
                        BeanUtils.copyProperties(item, sysDictType);
                        sysDictType.setDictId(target.getId());
                        R<Boolean> result = remoteDictService.updateDictType(sysDictType);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "delete" -> {
                        if (item.getDictId() == null && (item.getDictType() == null || item.getDictType().isEmpty())) {
                            batch.addFail(label, "缺少字典类型编码或字典ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchTarget(item,
                            "匹配到多条记录，请使用更精确的字典类型编码");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        R<Boolean> result = remoteDictService.deleteDictType(target.getId());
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
        }, "批量字典类型管理");
    }

    @Tool(name = "批量字典数据管理", description = "批量新增、修改、删除字典数据。operationType：add 新增 / update 修改 / delete 删除；dictDataList：字典数据列表。新增需填字典类型编码(dictType)、字典标签、字典键值等必填信息，可填写排序、状态、备注，未填排序默认0、状态默认正常；修改需携带字典编码(dictCode)，或字典类型编码加字典标签(dictLabel)用于定位，可填写键值、排序、状态、备注；删除按字典编码定位，或字典类型编码加字典标签定位。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult batchDictDataCrud(
            @ToolParam(description = "操作类型：add 新增 / update 修改 / delete 删除") String operationType,
            @ToolParam(description = "字典数据信息列表") List<SysDictDataBo> dictDataList,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_CRUD);
            }
            String op = operationType.toLowerCase();
            if (!List.of("add", "update", "delete").contains(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete");
            }
            AjaxResult sizeCheck = checkBatchSize(dictDataList, "字典数据");
            if (sizeCheck != null) {
                return sizeCheck;
            }
            if ("add".equals(op)) {
                for (SysDictDataBo item : dictDataList) {
                    AjaxResult validateResult = validate(item);
                    if (validateResult != null) {
                        return validateResult;
                    }
                }
            }
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("operationType", op);
                args.put("dictDataList", dictDataList.stream().map(this::toMap).toList());
                String detail = "delete".equals(op)
                    ? "：" + joinNames(dictDataList.stream().map(this::dictDataLabelOf).toList())
                    : "";
                return confirmResult("批量字典数据管理", op, "确认批量" + opLabel(op) + "字典数据",
                    "即将批量" + opLabel(op) + " " + dictDataList.size() + " 条字典数据" + detail + "，请确认是否继续。", args);
            }
            BatchResult batch = new BatchResult("成功" + opLabel(op) + "：", "以下字典数据" + opLabel(op) + "失败：");
            for (SysDictDataBo item : dictDataList) {
                String label = dictDataLabelOf(item);
                switch (op) {
                    case "add" -> {
                        SysDictData sysDictData = new SysDictData();
                        BeanUtils.copyProperties(item, sysDictData);
                        if (sysDictData.getStatus() == null || sysDictData.getStatus().isEmpty()) {
                            sysDictData.setStatus("0");
                        }
                        if (sysDictData.getDictSort() == null) {
                            sysDictData.setDictSort(0L);
                        }
                        R<Boolean> result = remoteDictService.addDictData(sysDictData);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "update" -> {
                        if (item.getDictCode() == null
                            && (item.getDictType() == null || item.getDictType().isEmpty()
                                || item.getDictLabel() == null || item.getDictLabel().isEmpty())) {
                            batch.addFail(label, "缺少字典类型编码和字典标签");
                            continue;
                        }
                        TargetResolution target = resolveBatchTarget(item, "匹配到多条记录，请携带字典编码");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        SysDictData sysDictData = new SysDictData();
                        BeanUtils.copyProperties(item, sysDictData);
                        sysDictData.setDictCode(target.getId());
                        R<Boolean> result = remoteDictService.updateDictData(sysDictData);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "delete" -> {
                        if (item.getDictCode() == null
                            && (item.getDictType() == null || item.getDictType().isEmpty()
                                || item.getDictLabel() == null || item.getDictLabel().isEmpty())) {
                            batch.addFail(label, "缺少字典类型编码和字典标签");
                            continue;
                        }
                        TargetResolution target = resolveBatchTarget(item, "匹配到多条记录，请携带字典编码");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        R<Boolean> result = remoteDictService.deleteDictData(target.getId());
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
        }, "批量字典数据管理");
    }

    /**
     * 批量字典类型场景的目标解析：失败时用 response 承载「不存在/匹配多条」提示，便于逐条汇总
     */
    private TargetResolution resolveBatchTarget(SysDictTypeBo item, String multipleMessage) {
        return resolveTargetId(item, item.getDictId(), "dictType",
            "缺少字典类型编码或字典ID", "字典类型",
            () -> getDictTypesByConditions(item), SysDictType::getDictId,
            dictTypes -> AjaxResult.error(multipleMessage));
    }

    /**
     * 批量字典数据场景的目标解析：按字典编码定位，或字典类型编码加字典标签定位
     */
    private TargetResolution resolveBatchTarget(SysDictDataBo item, String multipleMessage) {
        return resolveTargetId(item, item.getDictCode(), "dictLabel",
            "缺少字典类型编码和字典标签", "字典数据",
            () -> getDictDatasByConditions(item), SysDictData::getDictCode,
            dictDatas -> AjaxResult.error(multipleMessage));
    }

    private String dictTypeLabelOf(SysDictTypeBo dictTypeBo) {
        return dictTypeBo.getDictType() != null && !dictTypeBo.getDictType().isEmpty()
            ? dictTypeBo.getDictType() : "ID=" + dictTypeBo.getDictId();
    }

    private String dictDataLabelOf(SysDictDataBo dictDataBo) {
        String type = dictDataBo.getDictType() != null ? dictDataBo.getDictType() : "未知类型";
        String label = dictDataBo.getDictLabel() != null ? dictDataBo.getDictLabel() : "ID=" + dictDataBo.getDictCode();
        return type + "/" + label;
    }

    private List<SysDictTypeBo> toDictTypeBoList(List<String> dictTypes) {
        List<SysDictTypeBo> list = new ArrayList<>();
        if (dictTypes == null) {
            return list;
        }
        for (String dictType : dictTypes) {
            SysDictTypeBo bo = new SysDictTypeBo();
            bo.setDictType(dictType);
            list.add(bo);
        }
        return list;
    }
}
