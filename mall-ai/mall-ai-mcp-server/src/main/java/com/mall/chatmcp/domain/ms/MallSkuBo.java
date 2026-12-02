package com.mall.chatmcp.domain.ms;

import java.math.BigDecimal;

/**
 * 商品SKU管理工具参数
 */
public class MallSkuBo {

    /** SKU ID，修改/删除时优先使用 */
    private Long id;

    /** 所属商品ID，新增必填 */
    private Long spuId;

    /** SKU名称，新增必填 */
    private String skuName;

    /** 价格 */
    private BigDecimal price;

    /** 标题 */
    private String skuTitle;

    /** 副标题 */
    private String skuSubtitle;

    /** 默认图片 */
    private String skuDefaultImg;

    /** 销量 */
    private Long saleCount;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getSpuId() {
        return spuId;
    }

    public void setSpuId(Long spuId) {
        this.spuId = spuId;
    }

    public String getSkuName() {
        return skuName;
    }

    public void setSkuName(String skuName) {
        this.skuName = skuName;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public String getSkuTitle() {
        return skuTitle;
    }

    public void setSkuTitle(String skuTitle) {
        this.skuTitle = skuTitle;
    }

    public String getSkuSubtitle() {
        return skuSubtitle;
    }

    public void setSkuSubtitle(String skuSubtitle) {
        this.skuSubtitle = skuSubtitle;
    }

    public String getSkuDefaultImg() {
        return skuDefaultImg;
    }

    public void setSkuDefaultImg(String skuDefaultImg) {
        this.skuDefaultImg = skuDefaultImg;
    }

    public Long getSaleCount() {
        return saleCount;
    }

    public void setSaleCount(Long saleCount) {
        this.saleCount = saleCount;
    }
}
