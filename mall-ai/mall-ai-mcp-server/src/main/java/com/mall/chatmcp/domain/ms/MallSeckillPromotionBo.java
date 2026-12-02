package com.mall.chatmcp.domain.ms;

/**
 * 秒杀活动管理工具参数
 */
public class MallSeckillPromotionBo {

    /** 活动ID */
    private Long id;

    /** 活动标题 */
    private String title;

    /** 开始日期，格式 yyyy-MM-dd */
    private String startTime;

    /** 结束日期，格式 yyyy-MM-dd */
    private String endTime;

    /** 上下线状态，0 下线，1 上线 */
    private Long status;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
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

    public Long getStatus() {
        return status;
    }

    public void setStatus(Long status) {
        this.status = status;
    }
}
