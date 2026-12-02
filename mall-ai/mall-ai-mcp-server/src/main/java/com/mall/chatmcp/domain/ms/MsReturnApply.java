package com.mall.chatmcp.domain.ms;

import java.math.BigDecimal;

/**
 * 商城售后申请（mall-ms 内部接口返回）
 */
public record MsReturnApply(Long id, String orderSn, BigDecimal returnAmount,
                            Integer status, String handleNote, String reason) {
}
