package com.mall.ms.api;

import com.mall.common.core.domain.R;
import com.mall.common.core.utils.DateUtils;
import com.mall.common.security.annotation.InnerAuth;
import com.mall.ms.oms.domain.OmsOrder;
import com.mall.ms.oms.domain.OmsOrderReturnApply;
import com.mall.ms.oms.service.IOmsOrderReturnApplyService;
import com.mall.ms.oms.service.IOmsOrderService;
import com.mall.ms.pms.domain.PmsBrand;
import com.mall.ms.pms.domain.PmsCategory;
import com.mall.ms.pms.domain.PmsCommentReplay;
import com.mall.ms.pms.domain.PmsSkuInfo;
import com.mall.ms.pms.domain.PmsSpuComment;
import com.mall.ms.pms.domain.PmsSpuInfo;
import com.mall.ms.pms.service.IPmsBrandService;
import com.mall.ms.pms.service.IPmsCategoryService;
import com.mall.ms.pms.service.IPmsCommentReplayService;
import com.mall.ms.pms.service.IPmsSkuInfoService;
import com.mall.ms.pms.service.IPmsSpuCommentService;
import com.mall.ms.pms.service.IPmsSpuInfoService;
import com.mall.ms.sms.domain.SmsCoupon;
import com.mall.ms.sms.domain.SmsSeckillPromotion;
import com.mall.ms.sms.service.ISmsCouponService;
import com.mall.ms.sms.service.ISmsSeckillPromotionService;
import com.mall.ms.ums.domain.UmsMember;
import com.mall.ms.ums.service.IUmsMemberService;
import com.mall.ms.wms.domain.WmsPurchase;
import com.mall.ms.wms.domain.WmsPurchaseDetail;
import com.mall.ms.wms.domain.WmsWareSku;
import com.mall.ms.wms.service.IWmsPurchaseDetailService;
import com.mall.ms.wms.service.IWmsPurchaseService;
import com.mall.ms.wms.service.IWmsWareSkuService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * AI 助手内部调用接口：为 MCP 工具提供受控的商品、订单、库存操作能力。
 * 仅允许服务内部调用（FROM_SOURCE=inner）。
 */
@RestController
@RequestMapping("/api/ms")
public class MsAiApiController {

    private final IPmsSpuInfoService pmsSpuInfoService;
    private final IOmsOrderService omsOrderService;
    private final IOmsOrderReturnApplyService omsOrderReturnApplyService;
    private final IWmsWareSkuService wmsWareSkuService;
    private final IWmsPurchaseService wmsPurchaseService;
    private final IWmsPurchaseDetailService wmsPurchaseDetailService;
    private final ISmsCouponService smsCouponService;
    private final ISmsSeckillPromotionService smsSeckillPromotionService;
    private final IUmsMemberService umsMemberService;
    private final IPmsSkuInfoService pmsSkuInfoService;
    private final IPmsBrandService pmsBrandService;
    private final IPmsCategoryService pmsCategoryService;
    private final IPmsSpuCommentService pmsSpuCommentService;
    private final IPmsCommentReplayService pmsCommentReplayService;

    public MsAiApiController(IPmsSpuInfoService pmsSpuInfoService,
                             IOmsOrderService omsOrderService,
                             IOmsOrderReturnApplyService omsOrderReturnApplyService,
                             IWmsWareSkuService wmsWareSkuService,
                             IWmsPurchaseService wmsPurchaseService,
                             IWmsPurchaseDetailService wmsPurchaseDetailService,
                             ISmsCouponService smsCouponService,
                             ISmsSeckillPromotionService smsSeckillPromotionService,
                             IUmsMemberService umsMemberService,
                             IPmsSkuInfoService pmsSkuInfoService,
                             IPmsBrandService pmsBrandService,
                             IPmsCategoryService pmsCategoryService,
                             IPmsSpuCommentService pmsSpuCommentService,
                             IPmsCommentReplayService pmsCommentReplayService) {
        this.pmsSpuInfoService = pmsSpuInfoService;
        this.omsOrderService = omsOrderService;
        this.omsOrderReturnApplyService = omsOrderReturnApplyService;
        this.wmsWareSkuService = wmsWareSkuService;
        this.wmsPurchaseService = wmsPurchaseService;
        this.wmsPurchaseDetailService = wmsPurchaseDetailService;
        this.smsCouponService = smsCouponService;
        this.smsSeckillPromotionService = smsSeckillPromotionService;
        this.umsMemberService = umsMemberService;
        this.pmsSkuInfoService = pmsSkuInfoService;
        this.pmsBrandService = pmsBrandService;
        this.pmsCategoryService = pmsCategoryService;
        this.pmsSpuCommentService = pmsSpuCommentService;
        this.pmsCommentReplayService = pmsCommentReplayService;
    }

    /**
     * 按名称查询商品（用于名称转 ID）
     */
    @InnerAuth
    @GetMapping("/pms/spu/list")
    public R<List<PmsSpuInfo>> listSpu(@RequestParam(value = "spuName", required = false) String spuName) {
        PmsSpuInfo query = new PmsSpuInfo();
        query.setSpuName(spuName);
        return R.ok(pmsSpuInfoService.selectPmsSpuInfoList(query));
    }

    /**
     * 批量上架/下架商品：publishStatus 1 上架，0 下架
     */
    @InnerAuth
    @PostMapping("/pms/spu/publish")
    public R<Integer> publishSpu(@RequestBody Map<String, Object> body) {
        Object idsObj = body.get("ids");
        Object statusObj = body.get("publishStatus");
        if (!(idsObj instanceof List<?> ids) || ids.isEmpty()) {
            return R.fail("商品ID列表不能为空");
        }
        if (!(statusObj instanceof Number status)) {
            return R.fail("上架状态不能为空");
        }
        int updated = 0;
        for (Object item : ids) {
            if (!(item instanceof Number idNum)) {
                continue;
            }
            Long id = idNum.longValue();
            if (pmsSpuInfoService.selectPmsSpuInfoById(id) == null) {
                continue;
            }
            PmsSpuInfo update = new PmsSpuInfo();
            update.setId(id);
            update.setPublishStatus(status.longValue());
            updated += pmsSpuInfoService.updatePmsSpuInfo(update);
        }
        return updated > 0 ? R.ok(updated) : R.fail("没有商品被更新");
    }

    /**
     * 按订单号查询订单
     */
    @InnerAuth
    @GetMapping("/oms/order/bySn/{orderSn}")
    public R<OmsOrder> getOrderBySn(@PathVariable("orderSn") String orderSn) {
        OmsOrder query = new OmsOrder();
        query.setOrderSn(orderSn);
        List<OmsOrder> orders = omsOrderService.selectOmsOrderList(query);
        if (orders == null || orders.isEmpty()) {
            return R.fail("订单不存在：" + orderSn);
        }
        return R.ok(orders.getFirst());
    }

    /**
     * 订单发货：待发货(1) -> 已发货(2)，写入物流公司与单号
     */
    @InnerAuth
    @PutMapping("/oms/order/deliver")
    public R<Boolean> deliverOrder(@RequestBody Map<String, Object> body) {
        String orderSn = asString(body.get("orderSn"));
        String deliveryCompany = asString(body.get("deliveryCompany"));
        String deliverySn = asString(body.get("deliverySn"));
        if (isBlank(orderSn)) {
            return R.fail("订单号不能为空");
        }
        if (isBlank(deliveryCompany)) {
            return R.fail("物流公司不能为空");
        }
        if (isBlank(deliverySn)) {
            return R.fail("物流单号不能为空");
        }
        OmsOrder query = new OmsOrder();
        query.setOrderSn(orderSn);
        List<OmsOrder> orders = omsOrderService.selectOmsOrderList(query);
        if (orders == null || orders.isEmpty()) {
            return R.fail("订单不存在：" + orderSn);
        }
        OmsOrder order = orders.getFirst();
        Long status = order.getStatus();
        if (status != null && status == 2L) {
            return R.fail("订单已发货");
        }
        if (status == null || status != 1L) {
            return R.fail("只有待发货订单可以发货，当前状态：" + status);
        }
        OmsOrder update = new OmsOrder();
        update.setId(order.getId());
        update.setStatus(2L);
        update.setDeliveryCompany(deliveryCompany);
        update.setDeliverySn(deliverySn);
        return omsOrderService.updateOmsOrder(update) > 0 ? R.ok(true) : R.fail("发货失败");
    }

    /**
     * 按 SKU + 仓库查询库存记录
     */
    @InnerAuth
    @GetMapping("/wms/sku/find")
    public R<WmsWareSku> findWareSku(@RequestParam("skuId") Long skuId, @RequestParam("wareId") Long wareId) {
        WmsWareSku query = new WmsWareSku();
        query.setSkuId(skuId);
        query.setWareId(wareId);
        List<WmsWareSku> list = wmsWareSkuService.selectWmsWareSkuList(query);
        if (list == null || list.isEmpty()) {
            return R.fail("未找到该 SKU 在指定仓库的库存记录");
        }
        return R.ok(list.getFirst());
    }

    /**
     * 更新库存：库存不得小于 0，也不得小于锁定库存
     */
    @InnerAuth
    @PutMapping("/wms/sku/stock")
    public R<Boolean> updateStock(@RequestBody Map<String, Object> body) {
        Object idObj = body.get("id");
        Object stockObj = body.get("stock");
        if (!(idObj instanceof Number idNum) || !(stockObj instanceof Number stockNum)) {
            return R.fail("库存ID和库存数量不能为空");
        }
        WmsWareSku exist = wmsWareSkuService.selectWmsWareSkuById(idNum.longValue());
        if (exist == null) {
            return R.fail("库存记录不存在");
        }
        long stock = stockNum.longValue();
        if (stock < 0) {
            return R.fail("库存不能小于 0");
        }
        long locked = exist.getStockLocked() == null ? 0 : exist.getStockLocked();
        if (stock < locked) {
            return R.fail("库存不能小于锁定库存：" + locked);
        }
        WmsWareSku update = new WmsWareSku();
        update.setId(exist.getId());
        update.setStock(stock);
        return wmsWareSkuService.updateWmsWareSku(update) > 0 ? R.ok(true) : R.fail("库存更新失败");
    }

    // ==================== 售后审核 ====================

    @InnerAuth
    @GetMapping("/oms/return/{id}")
    public R<OmsOrderReturnApply> getReturnApply(@PathVariable("id") Long id) {
        OmsOrderReturnApply apply = omsOrderReturnApplyService.selectOmsOrderReturnApplyById(id);
        return apply == null ? R.fail("售后申请不存在：" + id) : R.ok(apply);
    }

    @InnerAuth
    @GetMapping("/oms/return/list")
    public R<List<OmsOrderReturnApply>> listReturnApply(@RequestParam(value = "orderSn", required = false) String orderSn) {
        OmsOrderReturnApply query = new OmsOrderReturnApply();
        query.setOrderSn(orderSn);
        return R.ok(omsOrderReturnApplyService.selectOmsOrderReturnApplyList(query));
    }

    @InnerAuth
    @PutMapping("/oms/return/audit")
    public R<Boolean> auditReturnApply(@RequestBody Map<String, Object> body) {
        Object idObj = body.get("id");
        Object statusObj = body.get("status");
        if (!(idObj instanceof Number idNum) || !(statusObj instanceof Number statusNum)) {
            return R.fail("售后申请ID和审核状态不能为空");
        }
        Long id = idNum.longValue();
        long status = statusNum.longValue();
        if (status != 1L && status != 3L) {
            return R.fail("审核状态只能是 1（同意/退货中）或 3（拒绝）");
        }
        OmsOrderReturnApply exist = omsOrderReturnApplyService.selectOmsOrderReturnApplyById(id);
        if (exist == null) {
            return R.fail("售后申请不存在：" + id);
        }
        if (exist.getStatus() != null && exist.getStatus() != 0) {
            return R.fail("该售后申请已处理，当前状态：" + exist.getStatus());
        }
        OmsOrderReturnApply update = new OmsOrderReturnApply();
        update.setId(id);
        update.setStatus((int) status);
        update.setHandleTime(new Date());
        update.setHandleMan("AI助手");
        Object note = body.get("handleNote");
        if (note != null && !String.valueOf(note).isBlank()) {
            update.setHandleNote(String.valueOf(note));
        }
        Object amount = body.get("returnAmount");
        if (amount instanceof Number amountNum) {
            update.setReturnAmount(BigDecimal.valueOf(amountNum.doubleValue()));
        }
        return omsOrderReturnApplyService.updateOmsOrderReturnApply(update) > 0 ? R.ok(true) : R.fail("审核失败");
    }

    // ==================== 优惠券管理 ====================

    @InnerAuth
    @GetMapping("/sms/coupon/list")
    public R<List<SmsCoupon>> listCoupon(@RequestParam(value = "couponName", required = false) String couponName) {
        SmsCoupon query = new SmsCoupon();
        query.setCouponName(couponName);
        return R.ok(smsCouponService.selectSmsCouponList(query));
    }

    @InnerAuth
    @PostMapping("/sms/coupon/save")
    public R<Long> saveCoupon(@RequestBody Map<String, Object> body) {
        Object idObj = body.get("id");
        boolean update = idObj instanceof Number;
        SmsCoupon coupon = new SmsCoupon();
        if (update) {
            coupon.setId(((Number) idObj).longValue());
            if (smsCouponService.selectSmsCouponById(coupon.getId()) == null) {
                return R.fail("优惠券不存在：" + coupon.getId());
            }
        }
        String name = asString(body.get("couponName"));
        if (name != null) {
            coupon.setCouponName(name);
        }
        if (body.get("amount") instanceof Number amount) {
            coupon.setAmount(BigDecimal.valueOf(amount.doubleValue()));
        }
        if (body.get("num") instanceof Number num) {
            coupon.setNum(num.longValue());
        }
        if (body.get("publishCount") instanceof Number publishCount) {
            coupon.setPublishCount(publishCount.longValue());
        }
        if (body.get("perLimit") instanceof Number perLimit) {
            coupon.setPerLimit(perLimit.longValue());
        }
        if (body.get("minPoint") instanceof Number minPoint) {
            coupon.setMinPoint(BigDecimal.valueOf(minPoint.doubleValue()));
        }
        if (body.get("couponType") instanceof Number couponType) {
            coupon.setCouponType(couponType.intValue());
        }
        if (body.get("useType") instanceof Number useType) {
            coupon.setUseType(useType.intValue());
        }
        if (body.get("publish") instanceof Number publish) {
            coupon.setPublish(publish.intValue());
        }
        String note = asString(body.get("note"));
        if (note != null) {
            coupon.setNote(note);
        }
        Date start = parseDate(body.get("startTime"));
        Date end = parseDate(body.get("endTime"));
        if (start != null) {
            coupon.setStartTime(start);
        }
        if (end != null) {
            coupon.setEndTime(end);
        }

        if (!update) {
            if (coupon.getCouponName() == null || coupon.getCouponName().isBlank()) {
                return R.fail("优惠券名称不能为空");
            }
            if (coupon.getAmount() == null || coupon.getAmount().compareTo(BigDecimal.ZERO) < 0) {
                return R.fail("优惠券金额不能为空且不能小于 0");
            }
            if (coupon.getNum() == null || coupon.getNum() <= 0) {
                return R.fail("发行数量必须大于 0");
            }
            if (coupon.getPublishCount() == null) {
                coupon.setPublishCount(coupon.getNum());
            }
            if (coupon.getStartTime() == null || coupon.getEndTime() == null) {
                return R.fail("开始时间和结束时间不能为空");
            }
            if (!coupon.getStartTime().before(coupon.getEndTime())) {
                return R.fail("开始时间必须早于结束时间");
            }
            if (coupon.getCouponType() == null) {
                coupon.setCouponType(0);
            }
            if (coupon.getUseType() == null) {
                coupon.setUseType(0);
            }
            if (coupon.getPerLimit() == null) {
                coupon.setPerLimit(1L);
            }
            if (coupon.getMinPoint() == null) {
                coupon.setMinPoint(BigDecimal.ZERO);
            }
            if (coupon.getPublish() == null) {
                coupon.setPublish(0);
            }
            smsCouponService.insertSmsCoupon(coupon);
        } else {
            if (coupon.getStartTime() != null && coupon.getEndTime() != null
                    && !coupon.getStartTime().before(coupon.getEndTime())) {
                return R.fail("开始时间必须早于结束时间");
            }
            smsCouponService.updateSmsCoupon(coupon);
        }
        return R.ok(coupon.getId());
    }

    @InnerAuth
    @PostMapping("/sms/coupon/delete")
    public R<Integer> deleteCoupons(@RequestBody Map<String, Object> body) {
        Object idsObj = body.get("ids");
        if (!(idsObj instanceof List<?> ids) || ids.isEmpty()) {
            return R.fail("优惠券ID列表不能为空");
        }
        Long[] idArray = ids.stream()
            .filter(Number.class::isInstance)
            .map(item -> ((Number) item).longValue())
            .toArray(Long[]::new);
        if (idArray.length == 0) {
            return R.fail("优惠券ID列表不能为空");
        }
        return R.ok(smsCouponService.deleteSmsCouponByIds(idArray));
    }

    // ==================== 订单关闭 ====================

    @InnerAuth
    @PutMapping("/oms/order/close")
    public R<Boolean> closeOrder(@RequestBody Map<String, Object> body) {
        String orderSn = asString(body.get("orderSn"));
        String reason = asString(body.get("reason"));
        if (orderSn == null || orderSn.isBlank()) {
            return R.fail("订单号不能为空");
        }
        OmsOrder query = new OmsOrder();
        query.setOrderSn(orderSn.trim());
        List<OmsOrder> orders = omsOrderService.selectOmsOrderList(query);
        if (orders == null || orders.isEmpty()) {
            return R.fail("订单不存在：" + orderSn);
        }
        OmsOrder order = orders.getFirst();
        Long status = order.getStatus();
        if (status == null || (status != 0L && status != 1L)) {
            return R.fail("只有待付款或待发货订单可以关闭，当前状态：" + status);
        }
        OmsOrder update = new OmsOrder();
        update.setId(order.getId());
        update.setStatus(4L);
        if (reason != null && !reason.isBlank()) {
            String note = order.getNote();
            update.setNote((note == null || note.isBlank() ? "" : note + "；") + "关闭原因：" + reason);
        }
        return omsOrderService.updateOmsOrder(update) > 0 ? R.ok(true) : R.fail("关闭订单失败");
    }

    // ==================== 采购单创建 ====================

    @InnerAuth
    @PostMapping("/wms/purchase/create")
    @Transactional(rollbackFor = Exception.class)
    public R<Long> createPurchase(@RequestBody Map<String, Object> body) {
        Object wareIdObj = body.get("wareId");
        Object detailsObj = body.get("details");
        if (!(wareIdObj instanceof Number wareIdNum)) {
            return R.fail("仓库ID不能为空");
        }
        if (!(detailsObj instanceof List<?> details) || details.isEmpty()) {
            return R.fail("采购明细不能为空");
        }
        Long wareId = wareIdNum.longValue();
        List<Map<?, ?>> validDetails = new java.util.ArrayList<>();
        BigDecimal sum = BigDecimal.ZERO;
        for (Object obj : details) {
            if (!(obj instanceof Map<?, ?> detail)) {
                return R.fail("采购明细格式不正确");
            }
            Object skuIdObj = detail.get("skuId");
            Object skuNumObj = detail.get("skuNum");
            if (!(skuIdObj instanceof Number skuIdNum) || !(skuNumObj instanceof Number skuNumNum)) {
                return R.fail("采购明细必须提供 skuId 和 skuNum");
            }
            if (skuNumNum.longValue() <= 0) {
                return R.fail("采购数量必须大于 0，SKU：" + skuIdNum.longValue());
            }
            validDetails.add(detail);
            if (detail.get("skuPrice") instanceof Number price) {
                sum = sum.add(BigDecimal.valueOf(skuNumNum.longValue())
                    .multiply(BigDecimal.valueOf(price.doubleValue())));
            }
        }
        BigDecimal amount = body.get("amount") instanceof Number amountNum
            ? BigDecimal.valueOf(amountNum.doubleValue()) : sum;

        WmsPurchase purchase = new WmsPurchase();
        purchase.setWareId(wareId);
        purchase.setAssigneeName(asString(body.get("assigneeName")));
        purchase.setPhone(asString(body.get("phone")));
        if (body.get("priority") instanceof Number priority) {
            purchase.setPriority(priority.longValue());
        }
        purchase.setAmount(amount);
        purchase.setStatus(0L);
        wmsPurchaseService.insertWmsPurchase(purchase);
        Long purchaseId = purchase.getId();
        if (purchaseId == null) {
            return R.fail("采购单创建失败");
        }
        for (Map<?, ?> detail : validDetails) {
            WmsPurchaseDetail row = new WmsPurchaseDetail();
            row.setPurchaseId(purchaseId);
            row.setSkuId(((Number) detail.get("skuId")).longValue());
            row.setSkuNum(((Number) detail.get("skuNum")).longValue());
            row.setWareId(wareId);
            row.setSkuPrice(detail.get("skuPrice") instanceof Number price
                ? BigDecimal.valueOf(price.doubleValue()) : BigDecimal.ZERO);
            row.setStatus(0L);
            wmsPurchaseDetailService.insertWmsPurchaseDetail(row);
        }
        return R.ok(purchaseId);
    }

    // ==================== 秒杀活动管理 ====================

    @InnerAuth
    @GetMapping("/sms/seckill/promotion/list")
    public R<List<SmsSeckillPromotion>> listPromotions(@RequestParam(value = "title", required = false) String title) {
        SmsSeckillPromotion query = new SmsSeckillPromotion();
        query.setTitle(title);
        return R.ok(smsSeckillPromotionService.selectSmsSeckillPromotionList(query));
    }

    @InnerAuth
    @PostMapping("/sms/seckill/promotion/save")
    public R<Long> savePromotion(@RequestBody Map<String, Object> body) {
        Object idObj = body.get("id");
        boolean update = idObj instanceof Number;
        SmsSeckillPromotion promotion = new SmsSeckillPromotion();
        if (update) {
            promotion.setId(((Number) idObj).longValue());
            if (smsSeckillPromotionService.selectSmsSeckillPromotionById(promotion.getId()) == null) {
                return R.fail("秒杀活动不存在：" + promotion.getId());
            }
        }
        String title = asString(body.get("title"));
        if (title != null) {
            promotion.setTitle(title);
        }
        Date start = parseDate(body.get("startTime"));
        Date end = parseDate(body.get("endTime"));
        if (start != null) {
            promotion.setStartTime(start);
        }
        if (end != null) {
            promotion.setEndTime(end);
        }
        if (body.get("status") instanceof Number status) {
            promotion.setStatus(status.longValue());
        }
        if (!update) {
            if (promotion.getTitle() == null || promotion.getTitle().isBlank()) {
                return R.fail("活动标题不能为空");
            }
            if (promotion.getStartTime() == null || promotion.getEndTime() == null) {
                return R.fail("开始日期和结束日期不能为空");
            }
            if (promotion.getStartTime().after(promotion.getEndTime())) {
                return R.fail("开始日期不能晚于结束日期");
            }
            if (promotion.getStatus() == null) {
                promotion.setStatus(0L);
            }
            smsSeckillPromotionService.insertSmsSeckillPromotion(promotion);
        } else {
            if (promotion.getStartTime() != null && promotion.getEndTime() != null
                    && promotion.getStartTime().after(promotion.getEndTime())) {
                return R.fail("开始日期不能晚于结束日期");
            }
            smsSeckillPromotionService.updateSmsSeckillPromotion(promotion);
        }
        return R.ok(promotion.getId());
    }

    @InnerAuth
    @PostMapping("/sms/seckill/promotion/delete")
    public R<Integer> deletePromotions(@RequestBody Map<String, Object> body) {
        Object idsObj = body.get("ids");
        if (!(idsObj instanceof List<?> ids) || ids.isEmpty()) {
            return R.fail("秒杀活动ID列表不能为空");
        }
        Long[] idArray = ids.stream()
            .filter(Number.class::isInstance)
            .map(item -> ((Number) item).longValue())
            .toArray(Long[]::new);
        if (idArray.length == 0) {
            return R.fail("秒杀活动ID列表不能为空");
        }
        return R.ok(smsSeckillPromotionService.deleteSmsSeckillPromotionByIds(idArray));
    }

    // ==================== 会员管理 ====================

    @InnerAuth
    @GetMapping("/ums/member/list")
    public R<List<UmsMember>> listMember(@RequestParam(value = "username", required = false) String username) {
        UmsMember query = new UmsMember();
        query.setUsername(username);
        return R.ok(umsMemberService.selectUmsMemberList(query));
    }

    @InnerAuth
    @GetMapping("/ums/member/{id}")
    public R<UmsMember> getMember(@PathVariable("id") Long id) {
        UmsMember member = umsMemberService.selectUmsMemberById(id);
        return member == null ? R.fail("会员不存在：" + id) : R.ok(member);
    }

    @InnerAuth
    @PutMapping("/ums/member/update")
    public R<Boolean> updateMember(@RequestBody Map<String, Object> body) {
        Object idObj = body.get("id");
        if (!(idObj instanceof Number idNum)) {
            return R.fail("会员ID不能为空");
        }
        Long id = idNum.longValue();
        if (umsMemberService.selectUmsMemberById(id) == null) {
            return R.fail("会员不存在：" + id);
        }
        UmsMember update = new UmsMember();
        update.setId(id);
        if (body.get("status") instanceof Number status) {
            long value = status.longValue();
            if (value != 0L && value != 1L) {
                return R.fail("会员状态只能是 0（正常）或 1（冻结）");
            }
            update.setStatus(value);
        }
        if (body.get("levelId") instanceof Number levelId) {
            update.setLevelId(levelId.longValue());
        }
        if (body.get("integration") instanceof Number integration) {
            long value = integration.longValue();
            if (value < 0) {
                return R.fail("积分不能小于 0");
            }
            update.setIntegration(value);
        }
        if (body.get("growth") instanceof Number growth) {
            long value = growth.longValue();
            if (value < 0) {
                return R.fail("成长值不能小于 0");
            }
            update.setGrowth(value);
        }
        return umsMemberService.updateUmsMember(update) > 0 ? R.ok(true) : R.fail("会员更新失败");
    }

    // ==================== 商品SKU管理 ====================

    @InnerAuth
    @GetMapping("/pms/sku/list")
    public R<List<PmsSkuInfo>> listSku(@RequestParam(value = "skuName", required = false) String skuName) {
        PmsSkuInfo query = new PmsSkuInfo();
        query.setSkuName(skuName);
        return R.ok(pmsSkuInfoService.selectPmsSkuInfoList(query));
    }

    @InnerAuth
    @PostMapping("/pms/sku/save")
    public R<Long> saveSku(@RequestBody Map<String, Object> body) {
        Object idObj = body.get("id");
        boolean update = idObj instanceof Number;
        PmsSkuInfo sku = new PmsSkuInfo();
        if (update) {
            sku.setSkuId(((Number) idObj).longValue());
            if (pmsSkuInfoService.selectPmsSkuInfoBySkuId(sku.getSkuId()) == null) {
                return R.fail("SKU不存在：" + sku.getSkuId());
            }
        }
        if (body.get("spuId") instanceof Number spuId) {
            sku.setSpuId(spuId.longValue());
        }
        String skuName = asString(body.get("skuName"));
        if (skuName != null) {
            sku.setSkuName(skuName);
        }
        String skuTitle = asString(body.get("skuTitle"));
        if (skuTitle != null) {
            sku.setSkuTitle(skuTitle);
        }
        String skuSubtitle = asString(body.get("skuSubtitle"));
        if (skuSubtitle != null) {
            sku.setSkuSubtitle(skuSubtitle);
        }
        String skuDefaultImg = asString(body.get("skuDefaultImg"));
        if (skuDefaultImg != null) {
            sku.setSkuDefaultImg(skuDefaultImg);
        }
        if (body.get("saleCount") instanceof Number saleCount) {
            sku.setSaleCount(saleCount.longValue());
        }
        if (body.get("price") instanceof Number price) {
            BigDecimal value = BigDecimal.valueOf(price.doubleValue());
            if (value.compareTo(BigDecimal.ZERO) < 0) {
                return R.fail("SKU价格不能小于 0");
            }
            sku.setPrice(value);
        }
        if (!update) {
            if (sku.getSpuId() == null) {
                return R.fail("所属商品 spuId 不能为空");
            }
            if (isBlank(sku.getSkuName())) {
                return R.fail("SKU名称不能为空");
            }
            pmsSkuInfoService.insertPmsSkuInfo(sku);
        } else {
            pmsSkuInfoService.updatePmsSkuInfo(sku);
        }
        return R.ok(sku.getSkuId());
    }

    @InnerAuth
    @PostMapping("/pms/sku/delete")
    public R<Integer> deleteSkus(@RequestBody Map<String, Object> body) {
        Long[] ids = toLongArray(body.get("ids"));
        if (ids == null) {
            return R.fail("SKU ID列表不能为空");
        }
        return R.ok(pmsSkuInfoService.deletePmsSkuInfoBySkuIds(ids));
    }

    // ==================== 品牌管理 ====================

    @InnerAuth
    @GetMapping("/pms/brand/list")
    public R<List<PmsBrand>> listBrand(@RequestParam(value = "name", required = false) String name) {
        PmsBrand query = new PmsBrand();
        query.setName(name);
        return R.ok(pmsBrandService.selectPmsBrandList(query));
    }

    @InnerAuth
    @PostMapping("/pms/brand/save")
    public R<Long> saveBrand(@RequestBody Map<String, Object> body) {
        Object idObj = body.get("brandId");
        boolean update = idObj instanceof Number;
        PmsBrand brand = new PmsBrand();
        if (update) {
            brand.setBrandId(((Number) idObj).longValue());
            if (pmsBrandService.selectPmsBrandByBrandId(brand.getBrandId()) == null) {
                return R.fail("品牌不存在：" + brand.getBrandId());
            }
        }
        String name = asString(body.get("name"));
        if (name != null) {
            brand.setName(name);
        }
        String logo = asString(body.get("logo"));
        if (logo != null) {
            brand.setLogo(logo);
        }
        String descript = asString(body.get("descript"));
        if (descript != null) {
            brand.setDescript(descript);
        }
        String firstLetter = asString(body.get("firstLetter"));
        if (firstLetter != null) {
            brand.setFirstLetter(firstLetter);
        }
        if (body.get("sort") instanceof Number sort) {
            brand.setSort(sort.longValue());
        }
        if (body.get("showStatus") instanceof Number showStatus) {
            brand.setShowStatus(showStatus.longValue());
        }
        if (!update) {
            if (isBlank(brand.getName())) {
                return R.fail("品牌名称不能为空");
            }
            pmsBrandService.insertPmsBrand(brand);
        } else {
            pmsBrandService.updatePmsBrand(brand);
        }
        return R.ok(brand.getBrandId());
    }

    @InnerAuth
    @PostMapping("/pms/brand/delete")
    public R<Integer> deleteBrands(@RequestBody Map<String, Object> body) {
        Long[] ids = toLongArray(body.get("ids"));
        if (ids == null) {
            return R.fail("品牌ID列表不能为空");
        }
        return R.ok(pmsBrandService.deletePmsBrandByBrandIds(ids));
    }

    // ==================== 分类管理 ====================

    @InnerAuth
    @GetMapping("/pms/category/list")
    public R<List<PmsCategory>> listCategory(@RequestParam(value = "name", required = false) String name) {
        PmsCategory query = new PmsCategory();
        query.setName(name);
        return R.ok(pmsCategoryService.selectPmsCategoryList(query));
    }

    @InnerAuth
    @GetMapping("/pms/category/{id}")
    public R<PmsCategory> getCategory(@PathVariable("id") Long id) {
        PmsCategory category = pmsCategoryService.selectPmsCategoryByCatId(id);
        return category == null ? R.fail("分类不存在：" + id) : R.ok(category);
    }

    @InnerAuth
    @PostMapping("/pms/category/save")
    public R<Long> saveCategory(@RequestBody Map<String, Object> body) {
        Object idObj = body.get("catId");
        boolean update = idObj instanceof Number;
        PmsCategory category = new PmsCategory();
        if (update) {
            category.setCatId(((Number) idObj).longValue());
            if (pmsCategoryService.selectPmsCategoryByCatId(category.getCatId()) == null) {
                return R.fail("分类不存在：" + category.getCatId());
            }
        }
        String name = asString(body.get("name"));
        if (name != null) {
            category.setName(name);
        }
        if (body.get("parentCid") instanceof Number parentCid) {
            category.setParentCid(parentCid.longValue());
        }
        if (body.get("catLevel") instanceof Number catLevel) {
            category.setCatLevel(catLevel.longValue());
        }
        if (body.get("showStatus") instanceof Number showStatus) {
            category.setShowStatus(showStatus.longValue());
        }
        if (body.get("sort") instanceof Number sort) {
            category.setSort(sort.longValue());
        }
        String icon = asString(body.get("icon"));
        if (icon != null) {
            category.setIcon(icon);
        }
        String productUnit = asString(body.get("productUnit"));
        if (productUnit != null) {
            category.setProductUnit(productUnit);
        }
        if (!update) {
            if (isBlank(category.getName())) {
                return R.fail("分类名称不能为空");
            }
            if (category.getParentCid() == null) {
                return R.fail("父分类ID不能为空");
            }
            if (category.getCatLevel() == null) {
                if (category.getParentCid() == 0L) {
                    category.setCatLevel(0L);
                } else {
                    PmsCategory parent = pmsCategoryService.selectPmsCategoryByCatId(category.getParentCid());
                    if (parent == null) {
                        return R.fail("父分类不存在：" + category.getParentCid());
                    }
                    category.setCatLevel(parent.getCatLevel() == null ? 1L : parent.getCatLevel() + 1);
                }
            }
            pmsCategoryService.insertPmsCategory(category);
        } else {
            pmsCategoryService.updatePmsCategory(category);
        }
        return R.ok(category.getCatId());
    }

    @InnerAuth
    @PostMapping("/pms/category/delete")
    public R<Integer> deleteCategories(@RequestBody Map<String, Object> body) {
        Long[] ids = toLongArray(body.get("ids"));
        if (ids == null) {
            return R.fail("分类ID列表不能为空");
        }
        return R.ok(pmsCategoryService.deletePmsCategoryByCatIds(ids));
    }

    // ==================== 商品评价管理 ====================

    @InnerAuth
    @GetMapping("/pms/comment/{id}")
    public R<PmsSpuComment> getComment(@PathVariable("id") Long id) {
        PmsSpuComment comment = pmsSpuCommentService.selectPmsSpuCommentById(id);
        return comment == null ? R.fail("评价不存在：" + id) : R.ok(comment);
    }

    @InnerAuth
    @PutMapping("/pms/comment/update")
    public R<Boolean> updateComment(@RequestBody Map<String, Object> body) {
        Object idObj = body.get("id");
        Object statusObj = body.get("showStatus");
        if (!(idObj instanceof Number idNum) || !(statusObj instanceof Number statusNum)) {
            return R.fail("评价ID和显示状态不能为空");
        }
        Long id = idNum.longValue();
        int showStatus = statusNum.intValue();
        if (showStatus != 0 && showStatus != 1) {
            return R.fail("显示状态只能是 0（不显示）或 1（显示）");
        }
        if (pmsSpuCommentService.selectPmsSpuCommentById(id) == null) {
            return R.fail("评价不存在：" + id);
        }
        PmsSpuComment update = new PmsSpuComment();
        update.setId(id);
        update.setShowStatus(showStatus);
        return pmsSpuCommentService.updatePmsSpuComment(update) > 0 ? R.ok(true) : R.fail("评价更新失败");
    }

    @InnerAuth
    @PostMapping("/pms/comment/reply")
    @Transactional(rollbackFor = Exception.class)
    public R<Long> replyComment(@RequestBody Map<String, Object> body) {
        Object commentIdObj = body.get("commentId");
        String content = asString(body.get("content"));
        if (!(commentIdObj instanceof Number commentIdNum)) {
            return R.fail("评价ID不能为空");
        }
        if (isBlank(content)) {
            return R.fail("回复内容不能为空");
        }
        Long commentId = commentIdNum.longValue();
        PmsSpuComment origin = pmsSpuCommentService.selectPmsSpuCommentById(commentId);
        if (origin == null) {
            return R.fail("评价不存在：" + commentId);
        }
        PmsSpuComment reply = new PmsSpuComment();
        reply.setSpuId(origin.getSpuId());
        reply.setSkuId(origin.getSkuId());
        reply.setSpuName(origin.getSpuName());
        reply.setMemberNickName("商家回复");
        reply.setContent(content);
        reply.setCommentType(1L);
        reply.setShowStatus(1);
        if (pmsSpuCommentService.insertPmsSpuComment(reply) <= 0) {
            return R.fail("回复失败");
        }
        PmsCommentReplay replay = new PmsCommentReplay();
        replay.setCommentId(commentId);
        replay.setReplyId(reply.getId());
        pmsCommentReplayService.insertPmsCommentReplay(replay);
        return R.ok(reply.getId());
    }

    @InnerAuth
    @PostMapping("/pms/comment/delete")
    public R<Integer> deleteComments(@RequestBody Map<String, Object> body) {
        Long[] ids = toLongArray(body.get("ids"));
        if (ids == null) {
            return R.fail("评价ID列表不能为空");
        }
        return R.ok(pmsSpuCommentService.deletePmsSpuCommentByIds(ids));
    }

    /**
     * 将请求体中的 ID 列表转换为 Long 数组，非法或为空时返回 null
     */
    private static Long[] toLongArray(Object value) {
        if (!(value instanceof List<?> list) || list.isEmpty()) {
            return null;
        }
        Long[] ids = list.stream()
            .filter(Number.class::isInstance)
            .map(item -> ((Number) item).longValue())
            .toArray(Long[]::new);
        return ids.length == 0 ? null : ids;
    }

    private static Date parseDate(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        return DateUtils.parseDate(text);
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
