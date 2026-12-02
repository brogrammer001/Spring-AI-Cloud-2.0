package com.mall.chatmcp.domain.ms;

/**
 * 品牌与分类管理工具参数（品牌使用 brandId 等字段，分类使用 catId 等字段）
 */
public class MallCatalogBo {

    /** 品牌ID，修改/删除品牌时优先使用 */
    private Long brandId;

    /** 分类ID，修改/删除分类时优先使用 */
    private Long catId;

    /** 品牌名/分类名 */
    private String name;

    /** 品牌logo地址 */
    private String logo;

    /** 品牌介绍 */
    private String descript;

    /** 品牌检索首字母 */
    private String firstLetter;

    /** 排序 */
    private Long sort;

    /** 父分类ID，新增分类必填 */
    private Long parentCid;

    /** 分类层级，不填时按父分类自动计算 */
    private Long catLevel;

    /** 显示状态，0 不显示，1 显示 */
    private Long showStatus;

    /** 分类图标地址 */
    private String icon;

    /** 分类计量单位 */
    private String productUnit;

    public Long getBrandId() {
        return brandId;
    }

    public void setBrandId(Long brandId) {
        this.brandId = brandId;
    }

    public Long getCatId() {
        return catId;
    }

    public void setCatId(Long catId) {
        this.catId = catId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLogo() {
        return logo;
    }

    public void setLogo(String logo) {
        this.logo = logo;
    }

    public String getDescript() {
        return descript;
    }

    public void setDescript(String descript) {
        this.descript = descript;
    }

    public String getFirstLetter() {
        return firstLetter;
    }

    public void setFirstLetter(String firstLetter) {
        this.firstLetter = firstLetter;
    }

    public Long getSort() {
        return sort;
    }

    public void setSort(Long sort) {
        this.sort = sort;
    }

    public Long getParentCid() {
        return parentCid;
    }

    public void setParentCid(Long parentCid) {
        this.parentCid = parentCid;
    }

    public Long getCatLevel() {
        return catLevel;
    }

    public void setCatLevel(Long catLevel) {
        this.catLevel = catLevel;
    }

    public Long getShowStatus() {
        return showStatus;
    }

    public void setShowStatus(Long showStatus) {
        this.showStatus = showStatus;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public String getProductUnit() {
        return productUnit;
    }

    public void setProductUnit(String productUnit) {
        this.productUnit = productUnit;
    }
}
