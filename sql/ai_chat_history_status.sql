-- ============================================================
-- AI 聊天历史：一轮对话 ID + 消息状态（方案 A/B 共用基础）
-- 目的：用户消息在请求入口先落库（PENDING），失败时置 FAILED，
--       避免后端异常中断导致用户提问在历史里凭空消失。
-- ============================================================

ALTER TABLE sys_chat_history
    ADD COLUMN message_id varchar(64) NULL COMMENT '一轮对话ID（USER/ASSISTANT 共用）' AFTER conversation_id,
    ADD COLUMN status varchar(16) NOT NULL DEFAULT 'SUCCESS' COMMENT '状态：PENDING/SUCCESS/FAILED' AFTER type,
    ADD COLUMN error_msg varchar(512) NULL COMMENT '失败原因摘要' AFTER status,
    ADD UNIQUE KEY uk_turn (conversation_id, message_id, type),
    ADD KEY idx_conv_seq (conversation_id, sequence_id);
