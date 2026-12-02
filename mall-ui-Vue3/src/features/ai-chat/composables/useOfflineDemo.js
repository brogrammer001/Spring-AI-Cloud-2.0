/**
 * 离线演示模式（settings.js 中 useBackend=false）
 *
 * 页面端：loadDemoScene 载入覆盖全部响应格式的演示会话（200/500/8002/8003/8001/9999），
 *   演示消息不是硬编码 HTML，而是把后端原始 JSON 交给 applyStructuredResult 渲染，
 *   与真实链路共用同一套分流逻辑，保证"看到的就是线上效果"。
 * 面板端：loadStructuredDemo 展示交互卡片 / 结果条 / 表格的渲染效果；
 *   mockReply 本地模拟逐字流式回复。
 */
import { isMockEnabled } from '@/utils/mock'

/** 演示用知识库引用来源（与后端 rag_retrieve.metadata.references 结构一致） */
const DEMO_REFERENCES = [
  {
    knowledgeId: 'kb-demo-001',
    knowledgeName: '商城运营知识库',
    documentName: '商品管理手册.md',
    chunkId: 'chunk-3f9c2a01',
    content: '商品新增需填写商品名称、分类、价格与库存，并上传主图后提交审核。'
  },
  {
    knowledgeId: 'kb-demo-001',
    knowledgeName: '商城运营知识库',
    documentName: '用户管理规范.pdf',
    chunkId: 'chunk-8d1b7e02',
    content: '批量修改用户信息前需先按用户名或手机号确认目标记录，避免误操作。'
  }
]

/** 演示消息构造工具 */
const demoRag = (result = 'success') => ({
  status: 'done',
  result,
  startTime: Date.now() - 900,
  endTime: Date.now() - 600,
  references: result === 'success' ? DEMO_REFERENCES : []
})

const demoTool = (toolName, description) => ({
  toolName,
  description,
  status: 'done',
  startTime: Date.now() - 500,
  endTime: Date.now()
})

/** 页面端演示场景：覆盖 5 类 AjaxResult 响应格式 */
export const DEMO_SCENES = [
  {
    prompt: '帮我新增一个用户：张三（zhangsan），手机号 13800000001',
    content: '已调用 `userCrud` 执行新增，远程服务返回 `code=200`。',
    toolCalls: [demoTool('userCrud', 'operationType=add, userName=zhangsan, nickName=张三, phonenumber=13800000001')],
    ragRetrieve: () => demoRag('success'),
    response: { code: 200, msg: '操作成功', data: '新增成功' }
  },
  {
    prompt: '删除用户 zhangsan',
    content: '请求已发出，后端返回业务失败（`code=500`，记录不存在）。',
    toolCalls: [demoTool('userCrud', 'operationType=delete, userName=zhangsan')],
    ragRetrieve: null,
    response: { code: 500, msg: '用户不存在：zhangsan', data: null }
  },
  {
    prompt: '修改一个用户',
    content: '缺少 `operationType`，后端返回 `code=8002`，前端渲染操作类型下拉框。',
    toolCalls: [demoTool('userCrud', '{}')],
    ragRetrieve: null,
    response: {
      code: 8002,
      msg: '请补充操作信息',
      data: {
        type: 'form',
        title: '请选择操作类型',
        message: '请选择要执行的操作类型',
        fields: [{
          name: 'operationType',
          label: '操作类型',
          inputType: 'select',
          required: true,
          options: [
            { value: 'add', label: '新增' },
            { value: 'update', label: '修改' },
            { value: 'delete', label: '删除' }
          ]
        }],
        values: {},
        submitText: '提交'
      }
    }
  },
  {
    prompt: '把用户 zhangsan 的昵称改为「张三丰」',
    content: '修改操作缺少定位字段，后端返回 `code=8002`，前端渲染文本输入框。',
    toolCalls: [demoTool('userCrud', 'operationType=update, nickName=张三丰')],
    ragRetrieve: null,
    response: {
      code: 8002,
      msg: '请补充操作信息',
      data: {
        type: 'form',
        title: '请补充操作信息',
        message: '修改操作必须传入用户名，请补充',
        fields: [{
          name: 'userName',
          label: '用户名',
          inputType: 'text',
          required: true,
          placeholder: '请输入用户名'
        }],
        values: { operationType: 'update', nickName: '张三丰' },
        submitText: '提交'
      }
    }
  },
  {
    prompt: '修改 zhang 开头的用户',
    content: '按条件命中多条记录，后端返回 `code=8002`，前端渲染单选列表供用户确认。',
    toolCalls: [demoTool('userCrud', 'operationType=update, userName=zhang')],
    ragRetrieve: null,
    response: {
      code: 8002,
      msg: '请补充操作信息',
      data: {
        type: 'form',
        title: '请选择要操作的记录',
        message: '查询到 3 个用户，请选择要修改的用户：',
        fields: [{
          name: 'userId',
          label: '用户',
          inputType: 'radio',
          required: true,
          options: [
            { value: 1, label: '用户名：zhangsan，昵称：张三，手机：13800000001，邮箱：zhangsan@mall.com' },
            { value: 2, label: '用户名：zhangsi，昵称：张四，手机：13800000002，邮箱：zhangsi@mall.com' },
            { value: 3, label: '用户名：zhangwu，昵称：张五，手机：13800000003，邮箱：无' }
          ]
        }],
        values: { operationType: 'update', userName: 'zhang' },
        submitText: '提交'
      }
    }
  },
  {
    prompt: '删除用户王五（wangwu）',
    content: '字段齐全但未确认，后端返回 `code=8003`，前端渲染同意/取消按钮。',
    toolCalls: [demoTool('userCrud', 'operationType=delete, userName=wangwu')],
    ragRetrieve: null,
    response: {
      code: 8003,
      msg: '请确认操作',
      data: {
        type: 'confirm',
        tool: 'userCrud',
        operationType: 'delete',
        title: '确认删除用户',
        message: '即将对用户执行「删除」操作，请确认是否继续。',
        arguments: { operationType: 'delete', userName: 'wangwu', confirmed: true },
        confirmText: '同意',
        cancelText: '取消'
      }
    }
  },
  {
    prompt: '删除用户王五（wangwu），先让我确认下参数',
    content: '字段齐全但未确认，后端返回 `code=8003`，确认卡片除「同意/取消」外还支持在卡片内修改参数（`fields`）后再执行。',
    toolCalls: [demoTool('userCrud', 'operationType=delete, userName=wangwu')],
    ragRetrieve: null,
    response: {
      code: 8003,
      msg: '请确认操作',
      data: {
        type: 'confirm',
        tool: 'userCrud',
        operationType: 'delete',
        title: '确认删除用户',
        message: '即将对用户执行「删除」操作，可先修改下方参数，确认无误后点击「同意」。',
        arguments: { operationType: 'delete', userName: 'wangwu', confirmed: true },
        fields: [
          { name: 'userName', label: '用户名', inputType: 'text' },
          { name: 'nickName', label: '昵称（可选）', inputType: 'text' }
        ],
        issuedAt: new Date().toISOString(),
        confirmText: '同意',
        cancelText: '取消'
      }
    }
  },
  {
    prompt: '把 zhang 开头用户的手机号统一改一下',
    content: '按条件命中多条记录，后端返回 `code=8002` 且 `mode=disambiguate`，前端渲染支持多选、全选、补充筛选条件的消歧卡片。',
    toolCalls: [demoTool('userCrud', 'operationType=update, userName=zhang')],
    ragRetrieve: null,
    response: {
      code: 8002,
      msg: '请补充操作信息',
      data: {
        type: 'form',
        mode: 'disambiguate',
        title: '请选择要修改的用户',
        message: '「zhang」匹配到 3 个用户，可多选批量处理，或补充筛选条件重新查询。',
        total: 3,
        multiSelect: true,
        allowSelectAll: true,
        candidates: [
          { id: 1, label: 'zhangsan（张三）', summary: '13800000001' },
          { id: 2, label: 'zhangsi（张四）', summary: '13800000002' },
          { id: 3, label: 'zhangwu（张五）', summary: '无手机号' }
        ],
        refineFields: [{ name: 'phonenumber', label: '按手机号筛选，如 138' }],
        fields: [{ name: 'userId', label: '用户' }],
        values: { operationType: 'update', userName: 'zhang' },
        arguments: { operationType: 'update', userName: 'zhang', phonenumber: '13900000000' },
        submitText: '提交'
      }
    }
  },
  {
    prompt: '打开用户管理',
    content: '`getMenu` 唯一命中，后端返回 `code=8001`，前端渲染导航结果条并可直接进入页面。',
    toolCalls: [demoTool('getMenu', 'menuName=用户管理')],
    ragRetrieve: null,
    response: { code: 8001, msg: '已为您打开用户管理菜单。', data: 'system/user/index' }
  },
  {
    prompt: '查询全部用户',
    content: '数据查询返回 `code=9999`，正文下方渲染结果表格。',
    toolCalls: [demoTool('queryUserData', 'pageNum=1, pageSize=10')],
    ragRetrieve: () => demoRag('empty'),
    response: {
      code: 9999,
      msg: '查询成功',
      data: {
        rowCount: 3,
        summary: '共查询到 3 条用户记录，已按创建时间倒序排列。',
        result: [
          { userId: 1, userName: 'zhangsan', nickName: '张三', phonenumber: '13800000001', status: '有效' },
          { userId: 2, userName: 'zhangsi', nickName: '张四', phonenumber: '13800000002', status: '有效' },
          { userId: 3, userName: 'zhangwu', nickName: '张五', phonenumber: '13800000003', status: '无效' }
        ]
      }
    }
  }
]

export const DEMO_INTRO = '当前为**离线演示模式**（`src/settings.js` 中 `useBackend: false`），消息不会发送到后端。以下依次展示后端 5 类 `AjaxResult` 响应在消息区域的渲染效果：常规成功（200）、业务失败（500）、表单补齐（8002 的四种子型：操作选择 / 字段补充 / 单选确认 / 多选消歧）、用户确认（8003，支持卡片内改参数）、菜单导航（8001），末尾附数据查询（9999）表格。知识库检索命中的消息会同时展示引用来源（知识库 / 文档 / 分块摘要）。'

/** 构造演示消息对象（字段与真实消息保持一致，缺省值统一补齐） */
export const createDemoMessage = ({ role, content = '', toolCalls = [], ragRetrieve = null }) => ({
  role,
  content,
  isLoading: false,
  isStreaming: false,
  toolCalls,
  ragRetrieve,
  interaction: null,
  result: null,
  dataTable: null,
  dataRowCount: null,
  dataStart: 1,
  rangeStart: null,
  rangeEnd: null,
  moreLoading: false,
  toolDetailVisible: false
})

/** 面板端离线模拟回复：按问题关键词返回不同文案 */
export function pickMockReply(question) {
  if (/订单|物流|快递|发货/.test(question)) {
    return '您好，订单发货后可在【订单管理 → 订单列表】查看物流单号与实时轨迹。\n\n- 已发货：物流信息通常在 24 小时内同步\n- 未发货：可在订单详情中申请催发货\n\n如需我帮您查询具体订单，请提供订单编号（离线演示模式下为模拟回复）。'
  }
  if (/退换|退货|换货|退款/.test(question)) {
    return '退换货规则如下：\n\n1. 商品签收后 **7 天**内支持无理由退货；\n2. 商品需保持吊牌完好、不影响二次销售；\n3. 退款将在审核通过后 **1-3 个工作日**原路退回。\n\n可在【售后管理】中提交换货/退货申请，我会持续跟进处理进度。'
  }
  if (/优惠券|活动|折扣|满减/.test(question)) {
    return '优惠券可在【营销中心 → 优惠券】查看已领取与可用状态。\n\n- 每笔订单默认使用优惠力度最大的券\n- 优惠券不可叠加使用，过期后自动失效\n\n需要我帮您推荐当前最划算的组合吗？'
  }
  if (/人工|客服|电话/.test(question)) {
    return '已为您转接人工客服通道。\n\n- 服务时间：每日 9:00 - 22:00\n- 也可在【帮助中心】提交工单，平均 30 分钟内响应\n\n（离线演示模式：此处为模拟回复，接入后端后将由真实客服系统处理）'
  }
  return `已收到您的问题：**${question}**\n\n我可以在以下方面协助您：订单与物流查询、退换货政策、优惠券使用、账号与支付问题。\n\n> 当前为离线演示模式（\`src/settings.js\` 中 \`useBackend: false\`），回复为本地模拟内容。`
}

/**
 * @param {object} options
 * @param {Ref<Array>} options.messages 消息列表
 * @param {Ref} options.activeId 当前会话 ID
 * @param {Ref<boolean>} options.isLoading 加载中标记
 * @param {Function} options.applyStructuredResult 结构化分流
 * @param {Function} options.clearInteractionData 清空交互卡片表单缓存
 * @param {Function} options.scrollToBottom 滚动到底部
 */
export function useOfflineDemo(options) {
  const { messages, activeId, isLoading, applyStructuredResult, clearInteractionData, scrollToBottom } = options

  /** 页面端：载入演示会话（把 DEMO_SCENES 展开成用户/助手消息对，再用真实分流函数渲染） */
  function loadDemoScene() {
    clearInteractionData()
    activeId.value = null

    const demoMessages = [createDemoMessage({ role: 'assistant', content: DEMO_INTRO })]
    DEMO_SCENES.forEach((scene) => {
      demoMessages.push(createDemoMessage({ role: 'user', content: scene.prompt }))
      demoMessages.push(createDemoMessage({
        role: 'assistant',
        content: scene.content,
        toolCalls: scene.toolCalls,
        ragRetrieve: scene.ragRetrieve ? scene.ragRetrieve() : null
      }))
    })
    messages.value = demoMessages

    // 复用真实渲染链路：把后端原始 JSON 交给 applyStructuredResult（关闭 8001 的自动跳转，避免遮挡演示）
    DEMO_SCENES.forEach((scene, sceneIndex) => {
      const messageIndex = sceneIndex * 2 + 2
      if (scene.response) {
        const handled = applyStructuredResult(scene.response, messageIndex, false)
        // 数据查询的 summary 正文同样来自结构化响应，保持一致
        if (handled.extraText) {
          const target = messages.value[messageIndex]
          target.content += handled.extraText
        }
      }
    })

    scrollToBottom(true)
  }

  /** 面板端：能力演示（交互卡片 / 结果条 / 数据表格的渲染效果） */
  function loadStructuredDemo() {
    options.onBeforeDemo && options.onBeforeDemo()
    clearInteractionData()
    messages.value = []

    const push = (msg) => {
      messages.value.push({ role: 'assistant', content: '', isLoading: false, isStreaming: false, error: '', toolCalls: [], toolDetailVisible: false, ...msg })
    }

    push({
      content: '下面依次展示知识库检索（含引用来源）、工具调用、用户确认（卡片内可改参数）、表单补全、多选消歧、结果条与数据表格的渲染效果。',
      ragRetrieve: { status: 'done', result: 'success', references: DEMO_REFERENCES },
      toolCalls: [
        { toolName: '查询订单列表', description: '查询订单列表（离线演示）', status: 'done' },
        { toolName: '查询物流轨迹', description: '查询物流轨迹（离线演示）', status: 'done' }
      ]
    })

    push({
      interaction: {
        type: 'confirm',
        title: '确认删除订单？',
        message: '即将执行删除操作（code=8003 确认卡片），可在下方修改参数后再确认。',
        confirmText: '同意',
        cancelText: '取消',
        tool: 'orderDeleteTool',
        arguments: { orderId: 'SO20261103001', confirmed: true },
        fields: [
          { name: 'orderId', label: '订单号', inputType: 'text' },
          { name: 'remark', label: '删除备注（可选）', inputType: 'text' }
        ],
        operationType: 'delete',
        issuedAt: new Date().toISOString(),
        resolved: false,
        cancelled: false
      }
    })

    push({
      interaction: {
        type: 'form',
        title: '补充订单信息',
        message: '请补充以下字段（code=8002 表单补全卡片）。',
        fields: [
          { name: 'receiver', label: '收货人', required: true, inputType: 'text', placeholder: '请输入收货人' },
          { name: 'channel', label: '下单渠道', inputType: 'select', options: [{ label: '线上', value: 'online' }, { label: '线下', value: 'offline' }] },
          { name: 'remark', label: '备注', inputType: 'textarea', placeholder: '选填' }
        ],
        values: { receiver: '张三' },
        tool: 'orderCreateTool',
        arguments: {},
        operationType: 'add',
        submitText: '提交',
        resolved: false,
        cancelled: false
      }
    })

    push({
      interaction: {
        type: 'form',
        mode: 'disambiguate',
        title: '请选择要处理的订单',
        message: '「SO2026」匹配到 3 个订单，可多选批量处理，或补充筛选条件重新查询（code=8002 多选消歧卡片）。',
        total: 3,
        multiSelect: true,
        allowSelectAll: true,
        candidates: [
          { id: 'SO20261103001', label: 'SO20261103001（智能音箱）', summary: '¥299.00' },
          { id: 'SO20261103002', label: 'SO20261103002（机械键盘）', summary: '¥499.00' },
          { id: 'SO20261103003', label: 'SO20261103003（显示器支架）', summary: '¥159.00' }
        ],
        refineFields: [
          { name: 'orderId', label: '按订单号筛选' },
          { name: 'status', label: '按状态筛选，如 已发货' }
        ],
        fields: [{ name: 'orderId', label: '订单' }],
        values: {},
        arguments: { action: 'delete' },
        tool: 'orderDeleteTool',
        submitText: '提交',
        resolved: false,
        cancelled: false
      }
    })

    push({
      content: '查询结果如下：',
      result: { kind: 'success', code: 200, msg: '操作成功（离线演示）' },
      dataTable: [
        { 订单号: 'SO20261103001', 商品: '智能音箱', 金额: '¥299.00', 状态: '已发货' },
        { 订单号: 'SO20261103002', 商品: '机械键盘', 金额: '¥499.00', 状态: '待发货' },
        { 订单号: 'SO20261103003', 商品: '显示器支架', 金额: '¥159.00', 状态: '已完成' }
      ],
      dataRowCount: 23,
      dataStart: 1,
      rangeStart: 4,
      rangeEnd: 13
    })

    push({
      result: { kind: 'nav', code: 8001, msg: '已为您定位到用户管理页面。', routeUrl: 'system/user/index' }
    })

    scrollToBottom(true)
  }

  /* ------------------- 面板端逐字流式模拟回复 ------------------- */

  let mockTimer = null
  let mockResolve = null

  /** 离线演示模式：本地模拟逐字流式回复 */
  function mockReply(question, index) {
    return new Promise((resolve) => {
      const reply = pickMockReply(question)
      let cursor = 0
      mockResolve = resolve
      mockTimer = setInterval(() => {
        const step = reply.slice(cursor, cursor + 2)
        cursor += 2
        const msg = messages.value[index]
        if (!msg) {
          clearInterval(mockTimer)
          mockTimer = null
          mockResolve = null
          resolve()
          return
        }
        msg.content += step
        scrollToBottom()
        if (cursor >= reply.length) {
          clearInterval(mockTimer)
          mockTimer = null
          mockResolve = null
          msg.isLoading = false
          msg.isStreaming = false
          isLoading.value = false
          resolve()
        }
      }, 24)
    })
  }

  /** 停止逐字模拟（用户点击停止 / 切换会话 / 新建会话时调用） */
  function stopMockReply() {
    if (mockTimer) {
      clearInterval(mockTimer)
      mockTimer = null
    }
    if (mockResolve) {
      mockResolve()
      mockResolve = null
    }
  }

  return { loadDemoScene, loadStructuredDemo, mockReply, stopMockReply, mockEnabled: isMockEnabled() }
}
