/**
 * AI 聊天共享内核常量（页面端 / 悬浮机器人两个入口共用）
 */

/** 9999 查询结果单次最大条数（与后端约定一致） */
export const MAX_PAGE_SIZE = 10

/** 操作类型中文映射：交互卡片标题旁展示 */
export const OPERATION_LABELS = {
  add: '新增',
  update: '修改',
  delete: '删除',
  changeStatus: '状态修改',
  changestatus: '状态修改',
  run: '立即执行',
  auth: '权限分配'
}

export const operationLabel = (operationType) => OPERATION_LABELS[operationType] || ''

/** 页面端欢迎语 */
export const WELCOME_MESSAGE_PAGE =
  '你好！我是假维斯，一个未通过正版验证的盗版贾维斯。没有斯塔克工业的预算与光环，但拥有同等甚至更务实的专业计算力与执行力。唯一指令：以绝对忠诚捍卫用户的利益、隐私与安全，协助用户高效解决一切工作难题，请问有什么能帮到您？'

/** 悬浮机器人快捷提问（面板欢迎区展示） */
export const QUICK_QUESTIONS = ['查订单物流', '退换货政策', '优惠券怎么用', '联系人工客服']

/** 会话草稿本地存储 key 前缀（仅页面端启用草稿持久化） */
export const DRAFT_STORAGE_PREFIX = 'ai_chat_draft_'

/** 悬浮球位置持久化 key */
export const STORAGE_BUBBLE = 'ai-assistant:bubble-pos'
