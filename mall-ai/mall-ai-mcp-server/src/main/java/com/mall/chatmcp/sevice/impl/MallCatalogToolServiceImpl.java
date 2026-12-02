package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.domain.ms.MallCatalogBo;
import com.mall.chatmcp.domain.ms.MsBrand;
import com.mall.chatmcp.domain.ms.MsCategory;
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
import java.util.Objects;

/**
 * 商城品牌与分类工具
 */
@Service
public class MallCatalogToolServiceImpl extends BaseToolServiceImpl {

    private static final String[][] OPS_CATALOG = {
        {"add", "新增"},
        {"update", "修改"},
        {"delete", "删除"}
    };

    @Resource
    private RemoteMsService remoteMsService;

    @Tool(name = "品牌与分类管理", description = "新增/修改/删除品牌或商品分类。targetType：brand 品牌 / category 分类；operationType：add 新增 / update 修改 / delete 删除；items：品牌或分类列表；品牌新增必填 name，分类新增必填 name、parentCid（catLevel 不填时按父分类自动计算）；修改和删除用对应ID或名称定位。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult manageCatalog(
            @ToolParam(description = "管理对象：brand 品牌 / category 分类") String targetType,
            @ToolParam(description = "操作类型：add 新增 / update 修改 / delete 删除") String operationType,
            @ToolParam(description = "品牌或分类列表") List<MallCatalogBo> items,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (targetType == null || targetType.isBlank()) {
                List<Map<String, Object>> options = new ArrayList<>();
                options.add(option("brand", "品牌"));
                options.add(option("category", "分类"));
                Map<String, Object> field = new LinkedHashMap<>();
                field.put("name", "targetType");
                field.put("label", "管理对象");
                field.put("inputType", "select");
                field.put("required", true);
                field.put("options", options);
                List<Map<String, Object>> fields = new ArrayList<>();
                fields.add(field);
                return formResult("请选择管理对象", "请选择要管理的是品牌还是商品分类", fields, new LinkedHashMap<>());
            }
            String target = targetType.trim().toLowerCase();
            boolean brand = "brand".equals(target);
            if (!brand && !"category".equals(target)) {
                return AjaxResult.error("不支持的管理对象：" + targetType + "，请使用：brand、category");
            }
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_CATALOG);
            }
            String op = operationType.trim().toLowerCase();
            if (!"add".equals(op) && !"update".equals(op) && !"delete".equals(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete");
            }
            String entity = brand ? "品牌" : "分类";
            AjaxResult sizeCheck = checkBatchSize(items, entity);
            if (sizeCheck != null) {
                return sizeCheck;
            }
            List<Map<String, Object>> resolved = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            for (MallCatalogBo item : items) {
                if (brand) {
                    if ("add".equals(op)) {
                        if (item.getName() == null || item.getName().isBlank()) {
                            return AjaxResult.error("新增品牌必须提供 name");
                        }
                    } else {
                        if (item.getBrandId() == null && (item.getName() == null || item.getName().isBlank())) {
                            return AjaxResult.error("修改或删除品牌需提供 brandId 或 name");
                        }
                        if (item.getBrandId() == null) {
                            R<List<MsBrand>> result = remoteMsService.listBrand(item.getName());
                            if (result.getCode() != 200 || result.getData() == null) {
                                return AjaxResult.error(result.getMsg());
                            }
                            List<MsBrand> matches = result.getData().stream()
                                .filter(record -> Objects.equals(item.getName(), record.name()))
                                .toList();
                            if (matches.isEmpty()) {
                                return AjaxResult.error("品牌不存在：" + item.getName());
                            }
                            if (matches.size() > 1) {
                                return AjaxResult.error("品牌名称重复，请提供 brandId：" + item.getName());
                            }
                            item.setBrandId(matches.getFirst().brandId());
                        }
                    }
                } else {
                    if ("add".equals(op)) {
                        if (item.getName() == null || item.getName().isBlank()) {
                            return AjaxResult.error("新增分类必须提供 name");
                        }
                        if (item.getParentCid() == null) {
                            return AjaxResult.error("新增分类必须提供 parentCid");
                        }
                        if (item.getCatLevel() == null) {
                            if (item.getParentCid() == 0L) {
                                item.setCatLevel(0L);
                            } else {
                                R<MsCategory> parent = remoteMsService.getCategory(item.getParentCid());
                                if (parent.getCode() != 200 || parent.getData() == null) {
                                    return AjaxResult.error("父分类不存在：" + item.getParentCid());
                                }
                                Long parentLevel = parent.getData().catLevel() == null ? 0L : parent.getData().catLevel();
                                item.setCatLevel(parentLevel + 1);
                            }
                        }
                    } else {
                        if (item.getCatId() == null && (item.getName() == null || item.getName().isBlank())) {
                            return AjaxResult.error("修改或删除分类需提供 catId 或 name");
                        }
                        if (item.getCatId() == null) {
                            R<List<MsCategory>> result = remoteMsService.listCategory(item.getName());
                            if (result.getCode() != 200 || result.getData() == null) {
                                return AjaxResult.error(result.getMsg());
                            }
                            List<MsCategory> matches = result.getData().stream()
                                .filter(record -> Objects.equals(item.getName(), record.name()))
                                .toList();
                            if (matches.isEmpty()) {
                                return AjaxResult.error("分类不存在：" + item.getName());
                            }
                            if (matches.size() > 1) {
                                return AjaxResult.error("分类名称重复，请提供 catId：" + item.getName());
                            }
                            item.setCatId(matches.getFirst().catId());
                        }
                    }
                }
                Map<String, Object> targetItem = new LinkedHashMap<>();
                targetItem.put("brandId", item.getBrandId());
                targetItem.put("catId", item.getCatId());
                targetItem.put("name", item.getName());
                targetItem.put("logo", item.getLogo());
                targetItem.put("descript", item.getDescript());
                targetItem.put("firstLetter", item.getFirstLetter());
                targetItem.put("sort", item.getSort());
                targetItem.put("parentCid", item.getParentCid());
                targetItem.put("catLevel", item.getCatLevel());
                targetItem.put("showStatus", item.getShowStatus());
                targetItem.put("icon", item.getIcon());
                targetItem.put("productUnit", item.getProductUnit());
                resolved.add(targetItem);
                labels.add(item.getName() == null || item.getName().isBlank()
                    ? "ID=" + (brand ? item.getBrandId() : item.getCatId()) : item.getName());
            }
            String action = "add".equals(op) ? "新增" : ("update".equals(op) ? "修改" : "删除");
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("targetType", target);
                args.put("operationType", op);
                args.put("items", resolved);
                return confirmResult("品牌与分类管理", op, "确认批量" + action + entity,
                    "即将" + action + " " + labels.size() + " 个" + entity + "：" + joinNames(labels) + "，请确认是否继续。", args);
            }
            if ("delete".equals(op)) {
                List<Long> ids = items.stream()
                    .map(item -> brand ? item.getBrandId() : item.getCatId())
                    .toList();
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("ids", ids);
                R<Integer> result = brand ? remoteMsService.deleteBrands(body) : remoteMsService.deleteCategories(body);
                if (result.getCode() != 200) {
                    return AjaxResult.error(result.getMsg());
                }
                return AjaxResult.success("成功删除 " + result.getData() + " 个" + entity);
            }
            int success = 0;
            List<String> failures = new ArrayList<>();
            for (MallCatalogBo item : items) {
                Map<String, Object> body = new LinkedHashMap<>();
                if (brand) {
                    body.put("brandId", item.getBrandId());
                    body.put("name", item.getName());
                    body.put("logo", item.getLogo());
                    body.put("descript", item.getDescript());
                    body.put("firstLetter", item.getFirstLetter());
                    body.put("sort", item.getSort());
                    body.put("showStatus", item.getShowStatus());
                } else {
                    body.put("catId", item.getCatId());
                    body.put("name", item.getName());
                    body.put("parentCid", item.getParentCid());
                    body.put("catLevel", item.getCatLevel());
                    body.put("showStatus", item.getShowStatus());
                    body.put("sort", item.getSort());
                    body.put("icon", item.getIcon());
                    body.put("productUnit", item.getProductUnit());
                }
                R<Long> result = brand ? remoteMsService.saveBrand(body) : remoteMsService.saveCategory(body);
                if (result.getCode() == 200) {
                    success++;
                } else {
                    failures.add((item.getName() == null ? "ID=" + (brand ? item.getBrandId() : item.getCatId()) : item.getName())
                        + "：" + result.getMsg());
                }
            }
            if (failures.isEmpty()) {
                return AjaxResult.success("成功" + action + " " + success + " 个" + entity);
            }
            return AjaxResult.success("成功" + action + " " + success + " 个" + entity + "，失败 " + failures.size()
                + " 个：" + String.join("；", failures));
        }, "品牌与分类管理");
    }

    private Map<String, Object> option(String value, String label) {
        Map<String, Object> opt = new LinkedHashMap<>();
        opt.put("value", value);
        opt.put("label", label);
        return opt;
    }
}
