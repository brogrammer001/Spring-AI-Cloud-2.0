package com.mall.chatmcp.domain.ms;

import java.math.BigDecimal;
import java.util.List;

/**
 * 采购单创建工具参数
 */
public class MallPurchaseBo {

    /** 仓库ID */
    private Long wareId;

    /** 采购人姓名 */
    private String assigneeName;

    /** 采购人电话 */
    private String phone;

    /** 优先级 */
    private Long priority;

    /** 总金额，不填自动按明细汇总 */
    private BigDecimal amount;

    /** 采购明细 */
    private List<MallPurchaseDetailBo> details;

    public Long getWareId() {
        return wareId;
    }

    public void setWareId(Long wareId) {
        this.wareId = wareId;
    }

    public String getAssigneeName() {
        return assigneeName;
    }

    public void setAssigneeName(String assigneeName) {
        this.assigneeName = assigneeName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public Long getPriority() {
        return priority;
    }

    public void setPriority(Long priority) {
        this.priority = priority;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public List<MallPurchaseDetailBo> getDetails() {
        return details;
    }

    public void setDetails(List<MallPurchaseDetailBo> details) {
        this.details = details;
    }
}
