package com.mall.chatmcp.domain.ms;

/**
 * 商城商品分类（mall-ms 内部接口返回）
 */
public record MsCategory(Long catId, String name, Long parentCid, Long catLevel) {
}
