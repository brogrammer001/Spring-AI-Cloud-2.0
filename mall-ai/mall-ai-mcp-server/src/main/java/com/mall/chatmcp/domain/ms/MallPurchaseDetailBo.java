package com.mall.chatmcp.domain.ms;

import java.math.BigDecimal;

/**
 * 采购单明细参数
 */
public class MallPurchaseDetailBo {

    /** SKU ID */
    private Long skuId;

    /** 采购数量 */
    private Long skuNum;

    /** 采购单价 */
    private BigDecimal skuPrice;

    public Long getSkuId() {
        return skuId;
    }

    public void setSkuId(Long skuId) {
        this.skuId = skuId;
    }

    public Long getSkuNum() {
        return skuNum;
    }

    public void setSkuNum(Long skuNum) {
        this.skuNum = skuNum;
    }

    public BigDecimal getSkuPrice() {
        return skuPrice;
    }

    public void setSkuPrice(BigDecimal skuPrice) {
        this.skuPrice = skuPrice;
    }
}
