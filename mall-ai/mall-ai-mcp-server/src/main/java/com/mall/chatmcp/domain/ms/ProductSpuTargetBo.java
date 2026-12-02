package com.mall.chatmcp.domain.ms;

/**
 * 商品上下架工具的目标参数：spuId 与 spuName 至少提供一个
 */
public class ProductSpuTargetBo {

    /** 商品ID */
    private Long spuId;

    /** 商品名称 */
    private String spuName;

    public Long getSpuId() {
        return spuId;
    }

    public void setSpuId(Long spuId) {
        this.spuId = spuId;
    }

    public String getSpuName() {
        return spuName;
    }

    public void setSpuName(String spuName) {
        this.spuName = spuName;
    }
}
