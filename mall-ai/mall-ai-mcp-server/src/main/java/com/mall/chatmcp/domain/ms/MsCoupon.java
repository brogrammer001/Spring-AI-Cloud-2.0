package com.mall.chatmcp.domain.ms;

import java.math.BigDecimal;

/**
 * 商城优惠券（mall-ms 内部接口返回）
 */
public record MsCoupon(Long id, String couponName, BigDecimal amount, Long num,
                       Long publishCount, Integer publish) {
}
