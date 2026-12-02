package com.mall.chatmcp.domain.ms;

/**
 * 商品评价管理工具参数
 */
public class MallCommentBo {

    /** 评价ID */
    private Long commentId;

    /** 回复内容，reply 时必填 */
    private String content;

    public Long getCommentId() {
        return commentId;
    }

    public void setCommentId(Long commentId) {
        this.commentId = commentId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
