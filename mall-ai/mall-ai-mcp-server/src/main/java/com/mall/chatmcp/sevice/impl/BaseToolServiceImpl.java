package com.mall.chatmcp.sevice.impl;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mall.chatmcp.bo.BaseConfirmBo;
import com.mall.chatmcp.sevice.BaseToolService;
import com.mall.common.core.annotation.FieldRemark;
import com.mall.common.core.web.domain.AjaxResult;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.Validator;

import java.lang.reflect.Field;
import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;

public abstract class BaseToolServiceImpl implements BaseToolService {

    protected final Logger logger = LoggerFactory.getLogger(getClass());

    protected Validator validator;

    /** 表单响应码：前端据此渲染输入框 */
    public static final int FORM_CODE = 8002;

    public static final String CONFIRMED_MSG = "首次调用会返回确认信息，用户点击同意后需携带 confirmed=true 再次调用。";

    /** 确认响应码：前端据此渲染同意/取消按钮 */
    public static final int CONFIRM_CODE = 8003;

    /** 批量操作单次最多处理条数，防止超大列表导致长时间执行 */
    protected static final int MAX_BATCH_SIZE = 100;

    /** 消歧表单一次最多展示的候选条数，超出部分提示用户补充筛选条件 */
    protected static final int MAX_CANDIDATES = 50;

    /** 常规增删改操作选项 */
    protected static final String[][] OPS_CRUD = {
        {"add", "新增"}, {"update", "修改"}, {"delete", "删除"}
    };

    /** 操作类型枚举：操作码 -> 中文标签 */
    private enum OperationType {
        ADD("add", "新增"),
        UPDATE("update", "修改"),
        DELETE("delete", "删除"),
        CHANGE_STATUS("changestatus", "状态修改"),
        RUN("run", "立即执行"),
        AUTH("auth", "分配");

        private final String code;
        private final String label;

        OperationType(String code, String label) {
            this.code = code;
            this.label = label;
        }

        /** 按操作码获取中文标签，未匹配时返回原操作码 */
        public static String labelOf(String code) {
            if (code == null) {
                return null;
            }
            for (OperationType type : values()) {
                if (type.code.equalsIgnoreCase(code)) {
                    return type.label;
                }
            }
            return code;
        }
    }

    private final ObjectMapper objectMapper = new ObjectMapper().setDefaultPropertyInclusion(JsonInclude.Include.NON_NULL);

    public void setValidator(Validator validator) {
        this.validator = validator;
    }

    /**
     * 参数校验：失败时返回 type=form 的结构化响应（前端按 fields 渲染输入框），成功返回 null
     */
    protected <T> AjaxResult validate(T obj) {
        BindingResult bindingResult = new BeanPropertyBindingResult(obj, obj.getClass().getSimpleName());
        validator.validate(obj, bindingResult);
        if (bindingResult.hasErrors()) {
            Map<String, Map<String, Object>> fieldMap = new LinkedHashMap<>();
            for (FieldError error : bindingResult.getFieldErrors()) {
                Map<String, Object> field = fieldMap.get(error.getField());
                if (field == null) {
                    field = buildField(obj, error.getField(), error.getDefaultMessage());
                    fieldMap.put(error.getField(), field);
                }
                if (Arrays.asList(error.getCodes()).contains("Size")) {
                    addSizeLimits(field, obj, error.getField());
                }
            }
            logger.warn("参数校验失败: {}", bindingResult.getAllErrors());
            return formResult("请补充操作信息", "以下必填信息不完整，请补充后提交",
                new ArrayList<>(fieldMap.values()), toMap(obj));
        }
        return null;
    }

    /**
     * 增删改通用流程：操作类型选择（表单）→ 必填字段补齐（表单）→ 用户确认（confirm）。
     * 返回 null 表示已确认且字段齐全，可执行具体操作。
     *
     * @param ops            支持的操作选项（用于选择表单与非法操作提示）
     * @param requiredFields update/delete 操作的定位必填字段（add 的必填由 Bean Validation 校验）
     */
    protected AjaxResult crudGate(Object bo, String tool, String entity, String[][] ops, String... requiredFields) {
        String operationType = (String) fieldValue(bo, "operationType");
        if (operationType == null || operationType.isEmpty()) {
            return operationForm(bo, ops);
        }
        switch (operationType.toLowerCase()) {
            case "add" -> {
                AjaxResult validateResult = validate(bo);
                if (validateResult != null) {
                    return validateResult;
                }
            }
            case "update", "delete" -> {
                if (!hasRecordId(bo)) {
                    for (String field : requiredFields) {
                        if (isEmptyValue(fieldValue(bo, field))) {
                            return formMissing(opLabel(operationType) + "操作必须传入"
                                + resolveLabel(bo, field) + "，请补充", bo, field);
                        }
                    }
                }
            }
            default -> {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：" + joinOpValues(ops));
            }
        }
        if (!isConfirmed(bo)) {
            return confirmCrud(tool, entity, operationType, toMap(bo), bo);
        }
        return null;
    }

    /**
     * 表单响应：前端按 fields 渲染输入框，提交时将用户填写值与 values/arguments 合并后重新调用工具
     */
    protected AjaxResult formResult(String title, String message, List<Map<String, Object>> fields, Map<String, Object> values) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("type", "form");
        data.put("title", title);
        data.put("message", message);
        data.put("fields", fields);
        data.put("values", values != null ? values : new LinkedHashMap<>());
        data.put("submitText", "提交");
        data.put("issuedAt", System.currentTimeMillis());
        return new AjaxResult(FORM_CODE, "请补充操作信息", data);
    }

    protected AjaxResult formResult(String title, String message, List<Map<String, Object>> fields, Object bo) {
        return formResult(title, message, fields, toMap(bo));
    }

    /**
     * 缺字段表单：按字段名列表生成输入框，values 取 BO 已有值（前端回填）
     */
    protected AjaxResult formMissing(String message, Object bo, String... fieldNames) {
        List<Map<String, Object>> fields = new ArrayList<>();
        for (String name : fieldNames) {
            fields.add(buildField(bo, name, null));
        }
        return formResult("请补充操作信息", message, fields, bo);
    }

    protected AjaxResult formMissing(String message, Map<String, Object> values, String... fieldNames) {
        List<Map<String, Object>> fields = new ArrayList<>();
        for (String name : fieldNames) {
            fields.add(buildField(null, name, null));
        }
        return formResult("请补充操作信息", message, fields, values);
    }

    /**
     * 单选表单：查询到多条匹配记录时，前端渲染单选框让用户选择一条。
     * option.value 为记录主键，option.label 为记录的可读描述。
     * 用户选择后，前端将 {selectFieldName: selectedId} 合并进 arguments 重新调用工具。
     */
    protected <T> AjaxResult formSelect(String message, Object bo, List<T> records,
                                        Function<T, Object> idGetter,
                                        Function<T, String> labelGetter,
                                        String selectFieldName,
                                        String selectFieldLabel) {
        if (records == null || records.isEmpty()) {
            return AjaxResult.error(message);
        }
        List<Map<String, Object>> opts = new ArrayList<>();
        for (T record : records) {
            Map<String, Object> opt = new LinkedHashMap<>();
            opt.put("value", idGetter.apply(record));
            opt.put("label", labelGetter.apply(record));
            opts.add(opt);
        }
        Map<String, Object> field = new LinkedHashMap<>();
        field.put("name", selectFieldName);
        field.put("label", selectFieldLabel);
        field.put("inputType", "radio");
        field.put("required", true);
        field.put("options", opts);
        field.put("message", message);
        List<Map<String, Object>> fields = new ArrayList<>();
        fields.add(field);
        return formResult("请选择要操作的记录", message, fields, bo);
    }

    /**
     * 多结果消歧表单：在单选基础上增加「全选删除」与「补充筛选条件」两种动作。
     * <p>前端根据 {@code data.mode=disambiguate} 渲染候选多选列表、全选按钮与筛选输入区：
     * <ul>
     *     <li>单选：回填候选 {@code id}（业务名称），走正常确认流程</li>
     *     <li>全选：提交 {@code action=selectAll} + {@code selectedNames}，本工具转调对应批量工具</li>
     *     <li>补充筛选：把 refineFields 的值合并进 arguments 重新调用本工具</li>
     * </ul>
     *
     * @param message         提示文案
     * @param bo              当前参数对象（用于回填 values）
     * @param records         匹配到的全部记录
     * @param idGetter        候选值的取值函数（返回业务名称，供全选与单选统一回传）
     * @param labelGetter     候选展示文案
     * @param summaryGetter   候选辅助说明（部门/状态下等，可为 null）
     * @param selectFieldName 单选字段名
     * @param selectFieldLabel 单选字段中文名
     * @param allowSelectAll  是否允许全选（删除为 true，修改为 false）
     * @param refineFields    补充筛选字段列表
     */
    protected <T> AjaxResult disambiguation(String message, Object bo, List<T> records,
                                            Function<T, Object> idGetter,
                                            Function<T, String> labelGetter,
                                            Function<T, String> summaryGetter,
                                            String selectFieldName,
                                            String selectFieldLabel,
                                            boolean allowSelectAll,
                                            List<Map<String, Object>> refineFields) {
        if (records == null || records.isEmpty()) {
            return AjaxResult.error(message);
        }
        int total = records.size();
        int limit = Math.min(total, MAX_CANDIDATES);
        List<Map<String, Object>> candidates = new ArrayList<>();
        List<Map<String, Object>> options = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            T record = records.get(i);
            Object id = idGetter.apply(record);
            String label = labelGetter.apply(record);
            Map<String, Object> candidate = new LinkedHashMap<>();
            candidate.put("id", id);
            candidate.put("label", label);
            if (summaryGetter != null) {
                candidate.put("summary", summaryGetter.apply(record));
            }
            candidates.add(candidate);

            Map<String, Object> option = new LinkedHashMap<>();
            option.put("value", id);
            option.put("label", label);
            options.add(option);
        }
        Map<String, Object> field = new LinkedHashMap<>();
        field.put("name", selectFieldName);
        field.put("label", selectFieldLabel);
        field.put("inputType", "radio");
        field.put("required", true);
        field.put("options", options);
        field.put("message", message);

        // 消歧表单的 arguments 不携带上轮选择动作，避免重新提交时误触发全选
        Map<String, Object> baseArguments = toMap(bo);
        baseArguments.remove("action");
        baseArguments.remove("selectedNames");

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("type", "form");
        data.put("mode", "disambiguate");
        data.put("title", "匹配到 " + total + " 条记录，请选择处理方式");
        data.put("message", total > limit
                ? "共匹配 " + total + " 条，仅展示前 " + limit + " 条。请补充筛选条件缩小范围后再操作。"
                : (allowSelectAll
                    ? "共匹配 " + total + " 条，可勾选后批量删除，或补充筛选条件缩小范围。"
                    : "共匹配 " + total + " 条，请选择一条，或补充筛选条件缩小范围。"));
        data.put("fields", new ArrayList<>(List.of(field)));
        data.put("values", baseArguments);
        data.put("arguments", baseArguments);
        data.put("submitText", "提交");
        data.put("candidates", candidates);
        data.put("total", total);
        data.put("truncated", total > limit);
        data.put("multiSelect", allowSelectAll);
        data.put("allowSelectAll", allowSelectAll);
        data.put("allowRefine", refineFields != null && !refineFields.isEmpty());
        data.put("refineFields", refineFields == null ? new ArrayList<>() : refineFields);
        data.put("issuedAt", System.currentTimeMillis());
        return new AjaxResult(FORM_CODE, message, data);
    }

    /** 构建消歧表单的补充筛选输入框 */
    protected Map<String, Object> refineField(String name, String label) {
        Map<String, Object> field = new LinkedHashMap<>();
        field.put("name", name);
        field.put("label", label);
        field.put("inputType", "input");
        return field;
    }

    /**
     * 是否已携带记录主键（单选回传），携带时跳过名称必填校验与重复查询
     */
    protected boolean hasRecordId(Object bo) {
        if (bo == null) {
            return false;
        }
        for (Class<?> c = bo.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                String name = f.getName();
                if ((name.endsWith("Id") || "dictCode".equals(name)) && !isEmptyValue(fieldValue(bo, name))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 操作类型选择表单（operationType 缺失时使用）
     */
    protected AjaxResult operationForm(Object bo, String[][] options) {
        List<Map<String, Object>> opts = new ArrayList<>();
        for (String[] option : options) {
            Map<String, Object> opt = new LinkedHashMap<>();
            opt.put("value", option[0]);
            opt.put("label", option[1]);
            opts.add(opt);
        }
        Map<String, Object> field = new LinkedHashMap<>();
        field.put("name", "operationType");
        field.put("label", "操作类型");
        field.put("inputType", "select");
        field.put("required", true);
        field.put("options", opts);
        List<Map<String, Object>> fields = new ArrayList<>();
        fields.add(field);
        return formResult("请选择操作类型", "请选择要执行的操作类型", fields, bo);
    }

    /**
     * 确认响应：前端渲染同意/取消按钮，用户点击同意后携带 arguments（含 confirmed=true）重新调用工具
     */
    protected AjaxResult confirmResult(String tool, String operationType, String title, String message, Map<String, Object> arguments) {
        return confirmResult(tool, operationType, title, message, arguments, null);
    }

    /**
     * 确认响应（带可编辑字段）：前端除同意/取消外，还可修改参数后再执行
     */
    protected AjaxResult confirmResult(String tool, String operationType, String title, String message,
                                       Map<String, Object> arguments, Object bo) {
        Map<String, Object> args = new LinkedHashMap<>();
        if (arguments != null) {
            args.putAll(arguments);
        }
        args.put("confirmed", true);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("type", "confirm");
        data.put("tool", tool);
        data.put("operationType", operationType);
        data.put("title", title);
        data.put("message", message);
        data.put("arguments", args);
        data.put("values", arguments == null ? new LinkedHashMap<>() : arguments);
        data.put("fields", buildEditableFields(bo, arguments));
        data.put("confirmText", "同意");
        data.put("cancelText", "取消");
        data.put("issuedAt", System.currentTimeMillis());
        return new AjaxResult(CONFIRM_CODE, "请确认操作", data);
    }

    /**
     * 从参数对象反射生成确认卡片的可编辑字段（排除操作类型、确认标志等控制字段）
     */
    private List<Map<String, Object>> buildEditableFields(Object bo, Map<String, Object> arguments) {
        List<Map<String, Object>> fields = new ArrayList<>();
        if (bo == null || arguments == null) {
            return fields;
        }
        Set<String> ignored = Set.of("operationType", "confirmed", "action", "selectedNames");
        for (Map.Entry<String, Object> entry : arguments.entrySet()) {
            String name = entry.getKey();
            if (ignored.contains(name)) {
                continue;
            }
            Object value = entry.getValue();
            if (value != null && !(value instanceof String) && !(value instanceof Number) && !(value instanceof Boolean)) {
                continue;
            }
            Field field = findField(bo.getClass(), name);
            FieldRemark remark = field == null ? null : field.getAnnotation(FieldRemark.class);
            if (remark != null && remark.excludeForm()) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", name);
            item.put("label", remark != null && remark.name() != null && !remark.name().isEmpty()
                ? remark.name() : name);
            item.put("inputType", value instanceof Number ? "number" : "text");
            item.put("required", false);
            item.put("value", value);
            fields.add(item);
        }
        return fields;
    }

    private Field findField(Class<?> clazz, String name) {
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    /**
     * 增删改确认（自动生成标题与提示语）
     */
    protected AjaxResult confirmCrud(String tool, String entity, String operationType, Map<String, Object> arguments) {
        return confirmCrud(tool, entity, operationType, arguments, null);
    }

    protected AjaxResult confirmCrud(String tool, String entity, String operationType,
                                     Map<String, Object> arguments, Object bo) {
        String op = opLabel(operationType);
        return confirmResult(tool, operationType, "确认" + op + entity,
            "即将对" + entity + "执行「" + op + "」操作，请确认是否继续。", arguments, bo);
    }

    /**
     * 判断用户是否已确认（前端点击同意按钮后 confirmed=true）
     */
    protected boolean isConfirmed(Object bo) {
        return bo instanceof BaseConfirmBo base && Boolean.TRUE.equals(base.getConfirmed());
    }

    /**
     * BO 转 Map（剔除 null 值与 confirmed），用于表单 values 回填与确认 arguments 重放
     */
    protected Map<String, Object> toMap(Object obj) {
        if (obj == null) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, Object> raw = objectMapper.convertValue(obj, new TypeReference<>() {});
            raw.remove("confirmed");
            raw.values().removeIf(Objects::isNull);
            return raw;
        } catch (Exception e) {
            logger.warn("BO转Map失败: {}", e.getMessage());
            return new LinkedHashMap<>();
        }
    }

    protected String opLabel(String operationType) {
        String label = OperationType.labelOf(operationType);
        return label == null ? "操作" : label;
    }

    /**
     * 构建表单字段：label 动态取 BO 字段上的 @JsonPropertyDescription 描述（首个分隔符前的短语），取不到则用字段名
     */
    private Map<String, Object> buildField(Object bo, String name, String message) {
        String label = resolveLabel(bo, name);
        Map<String, Object> field = new LinkedHashMap<>();
        field.put("name", name);
        field.put("label", label);
        field.put("inputType", "text");
        field.put("required", true);
        field.put("placeholder", "请输入" + label);
        if (message != null) {
            field.put("message", message);
        }
        return field;
    }

    /**
     * 沿父类链查找 BO 字段定义
     */
    private Field findField(Object bo, String name) {
        if (bo == null) {
            return null;
        }
        for (Class<?> c = bo.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // 字段定义在父类中，继续向上查找
            }
        }
        return null;
    }

    /**
     * 反射读取 BO 字段的 @JsonPropertyDescription，例如 "用户账号，例如 zhangsan" -> "用户账号"
     */
    private String resolveLabel(Object bo, String name) {
        if (bo != null) {
            for (Class<?> c = bo.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                try {
                    FieldRemark desc = c.getDeclaredField(name).getAnnotation(FieldRemark.class);
                    if (desc != null && !desc.name().isBlank()) {
                        return desc.name();
                    }
                    break;
                } catch (NoSuchFieldException ignored) {
                    // 字段定义在父类中，继续向上查找
                }
            }
        }
        return name;
    }

    /**
     * 在候选记录中匹配前端单选回传的主键，匹配不到返回 null
     */
    protected <T> Long matchSelectedId(List<T> records, Long selectedId, Function<T, Long> idGetter) {
        if (selectedId == null || records == null) {
            return null;
        }
        for (T record : records) {
            if (selectedId.equals(idGetter.apply(record))) {
                return selectedId;
            }
        }
        return null;
    }

    /**
     * 单条操作目标解析结果：{@code id} 非空表示解析成功；{@code response} 非空表示需直接返回前端
     */
    protected static final class TargetResolution {
        private final Long id;
        private final AjaxResult response;

        private TargetResolution(Long id, AjaxResult response) {
            this.id = id;
            this.response = response;
        }

        private static TargetResolution resolved(Long id) {
            return new TargetResolution(id, null);
        }

        private static TargetResolution failed(AjaxResult response) {
            return new TargetResolution(null, response);
        }

        protected boolean isResolved() {
            return id != null;
        }

        protected Long getId() {
            return id;
        }

        protected AjaxResult getResponse() {
            return response;
        }

        protected String getResponseMessage() {
            return response == null ? null : (String) response.get(AjaxResult.MSG_TAG);
        }
    }

    /**
     * 统一解析单条操作目标：主键优先；否则按名称查询，空结果报错、多条进入消歧（或单选）表单、唯一时取主键。
     * <p>用于替代各领域类中「ID优先 → 按名称查 → 多条反问 → 取 first」的重复逻辑。
     *
     * @param bo              当前参数对象（用于回填表单与读取名称）
     * @param id              已携带的主键，可为 null
     * @param nameField       BO 中的名称字段名，如 userName、jobName
     * @param missingMessage  名称为空时的提示语
     * @param entity          实体中文名，用于「xx不存在」提示
     * @param queryFn         查询候选记录
     * @param idFn            取记录主键
     * @param multipleHandler 匹配到多条时的响应构造（消歧表单或单选表单）
     */
    protected <T> TargetResolution resolveTargetId(
            Object bo, Long id,
            String nameField, String missingMessage, String entity,
            Supplier<List<T>> queryFn,
            Function<T, Long> idFn,
            Function<List<T>, AjaxResult> multipleHandler) {
        if (id != null) {
            return TargetResolution.resolved(id);
        }
        Object nameValue = fieldValue(bo, nameField);
        if (isEmptyValue(nameValue)) {
            return TargetResolution.failed(formMissing(missingMessage, bo, nameField));
        }
        List<T> records = queryFn.get();
        if (records == null || records.isEmpty()) {
            return TargetResolution.failed(AjaxResult.error(entity + "不存在：" + nameValue));
        }
        if (records.size() > 1) {
            return TargetResolution.failed(multipleHandler.apply(records));
        }
        return TargetResolution.resolved(idFn.apply(records.getFirst()));
    }

    /**
     * 为校验失败的字段补充 @Size 长度限制（仅校验不通过时返回）
     */
    private void addSizeLimits(Map<String, Object> field, Object bo, String name) {
        Field fieldDef = findField(bo, name);
        Size size = fieldDef != null ? fieldDef.getAnnotation(Size.class) : null;
        if (size == null) {
            return;
        }
        if (size.min() > 0) {
            field.put("minLength", size.min());
        }
        if (size.max() < Integer.MAX_VALUE) {
            field.put("maxLength", size.max());
        }
    }

    /** 反射读取 BO 字段值（沿父类链查找），取不到返回 null */
    private Object fieldValue(Object bo, String name) {
        if (bo == null) {
            return null;
        }
        for (Class<?> c = bo.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                var field = c.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(bo);
            } catch (NoSuchFieldException ignored) {
                // 字段定义在父类中，继续向上查找
            } catch (IllegalAccessException e) {
                return null;
            }
        }
        return null;
    }

    private boolean isEmptyValue(Object value) {
        return value == null
            || (value instanceof String s && s.isEmpty())
            || (value instanceof String[] arr && arr.length == 0);
    }

    private String joinOpValues(String[][] ops) {
        StringJoiner joiner = new StringJoiner("、");
        for (String[] op : ops) {
            joiner.add(op[0]);
        }
        return joiner.toString();
    }

    /**
     * 批量列表校验：为空或超过上限时返回错误，通过返回 null
     */
    protected AjaxResult checkBatchSize(List<?> list, String entity) {
        if (list == null || list.isEmpty()) {
            return AjaxResult.error(entity + "列表不能为空");
        }
        if (list.size() > MAX_BATCH_SIZE) {
            return AjaxResult.error("单次批量操作最多支持 " + MAX_BATCH_SIZE + " 条" + entity + "，当前为 " + list.size() + " 条");
        }
        return null;
    }

    /**
     * 名称列表拼接，用于确认文案展示操作规模
     */
    protected String joinNames(List<String> names) {
        return String.join("、", names);
    }

    /**
     * 批量操作结果汇总：逐条记录成功与失败明细。
     * 全部成功返回 success，存在失败返回 error（已成功项写入成功信息，失败项写明原因）。
     */
    protected static class BatchResult {
        private final String successTitle;
        private final String failTitle;
        private final StringBuilder successItems = new StringBuilder();
        private final StringBuilder failItems = new StringBuilder();

        protected BatchResult(String successTitle, String failTitle) {
            this.successTitle = successTitle;
            this.failTitle = failTitle;
        }

        protected void addSuccess(String item) {
            append(successItems, item);
        }

        protected void addFail(String item, String reason) {
            append(failItems, item + "：" + (reason == null ? "执行失败" : reason));
        }

        private void append(StringBuilder sb, String item) {
            if (!sb.isEmpty()) {
                sb.append("；");
            }
            sb.append(item);
        }

        protected AjaxResult toResult() {
            String success = successItems.isEmpty() ? "" : successTitle + successItems;
            if (failItems.isEmpty()) {
                return AjaxResult.success(success);
            }
            String fail = failTitle + failItems;
            return AjaxResult.error(success.isEmpty() ? fail : success + "。" + fail);
        }
    }

    protected AjaxResult executeWithErrorHandling(ToolCallback callback, String operationDesc) {
        try {
            logger.info("开始执行: {}", operationDesc);
            long startTime = System.currentTimeMillis();
            AjaxResult result = callback.execute();
            long endTime = System.currentTimeMillis();
            logger.info("执行完成: {}, 耗时: {}ms", operationDesc, endTime - startTime);
            return result;
        } catch (Exception e) {
            logger.error("执行失败: {}, 错误: {}", operationDesc, e.getMessage(), e);
            return AjaxResult.error("系统内部异常，" + operationDesc + "失败，请稍后再试。");
        }
    }

    @FunctionalInterface
    protected interface ToolCallback {
        AjaxResult execute() throws Exception;
    }

    protected void logOperation(String operationType, String entityName, Object result) {
        logger.info("{} {} 操作完成", operationType, entityName);
    }
}
