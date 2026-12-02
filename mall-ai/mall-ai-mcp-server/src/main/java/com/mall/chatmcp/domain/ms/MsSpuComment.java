package com.mall.chatmcp.domain.ms;

/**
 * 商城商品评价（mall-ms 内部接口返回）
 */
public record MsSpuComment(Long id, Long skuId, Long spuId, String spuName, String content, Integer showStatus) {
}
