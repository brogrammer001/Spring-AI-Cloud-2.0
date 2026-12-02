package com.mall.chatmcp.domain.ms;

import java.math.BigDecimal;

/**
 * 商城商品 SKU（mall-ms 内部接口返回）
 */
public record MsSkuInfo(Long skuId, Long spuId, String skuName, BigDecimal price) {
}
