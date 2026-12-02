package com.mall.chatmcp.domain.ms;

/**
 * 商城订单信息（mall-ms 内部接口返回）
 */
public record MsOrder(Long id, String orderSn, Long status,
                      String deliveryCompany, String deliverySn) {
}
