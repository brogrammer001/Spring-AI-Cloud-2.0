package com.mall.chatmcp.domain.ms;

import java.math.BigDecimal;

/**
 * 优惠券管理工具参数
 */
public class MallCouponBo {

    /** 优惠券ID，修改/删除时优先使用 */
    private Long id;

    /** 优惠券名称 */
    private String couponName;

    /** 面额 */
    private BigDecimal amount;

    /** 发行数量 */
    private Long num;

    /** 发放数量，不填默认等于发行数量 */
    private Long publishCount;

    /** 每人限领数量 */
    private Long perLimit;

    /** 使用门槛金额 */
    private BigDecimal minPoint;

    /** 优惠券类型，0 全场通用 */
    private Integer couponType;

    /** 使用类型，0 全场通用 */
    private Integer useType;

    /** 发布状态，0 未发布，1 已发布 */
    private Integer publish;

    /** 开始时间，格式 yyyy-MM-dd HH:mm:ss */
    private String startTime;

    /** 结束时间，格式 yyyy-MM-dd HH:mm:ss */
    private String endTime;

    /** 备注 */
    private String note;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCouponName() {
        return couponName;
    }

    public void setCouponName(String couponName) {
        this.couponName = couponName;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public Long getNum() {
        return num;
    }

    public void setNum(Long num) {
        this.num = num;
    }

    public Long getPublishCount() {
        return publishCount;
    }

    public void setPublishCount(Long publishCount) {
        this.publishCount = publishCount;
    }

    public Long getPerLimit() {
        return perLimit;
    }

    public void setPerLimit(Long perLimit) {
        this.perLimit = perLimit;
    }

    public BigDecimal getMinPoint() {
        return minPoint;
    }

    public void setMinPoint(BigDecimal minPoint) {
        this.minPoint = minPoint;
    }

    public Integer getCouponType() {
        return couponType;
    }

    public void setCouponType(Integer couponType) {
        this.couponType = couponType;
    }

    public Integer getUseType() {
        return useType;
    }

    public void setUseType(Integer useType) {
        this.useType = useType;
    }

    public Integer getPublish() {
        return publish;
    }

    public void setPublish(Integer publish) {
        this.publish = publish;
    }

    public String getStartTime() {
        return startTime;
    }

    public void setStartTime(String startTime) {
        this.startTime = startTime;
    }

    public String getEndTime() {
        return endTime;
    }

    public void setEndTime(String endTime) {
        this.endTime = endTime;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
