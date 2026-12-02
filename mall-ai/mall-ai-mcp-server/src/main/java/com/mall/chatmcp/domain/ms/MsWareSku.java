package com.mall.chatmcp.domain.ms;

/**
 * 商城库存信息（mall-ms 内部接口返回）
 */
public record MsWareSku(Long id, Long skuId, Long wareId, String skuName,
                        Long stock, Long stockLocked) {
}
