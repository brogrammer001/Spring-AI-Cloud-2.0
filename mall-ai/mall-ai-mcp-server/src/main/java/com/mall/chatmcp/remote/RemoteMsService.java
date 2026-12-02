package com.mall.chatmcp.remote;

import com.mall.chatmcp.domain.ms.MsBrand;
import com.mall.chatmcp.domain.ms.MsCategory;
import com.mall.chatmcp.domain.ms.MsCoupon;
import com.mall.chatmcp.domain.ms.MsMember;
import com.mall.chatmcp.domain.ms.MsOrder;
import com.mall.chatmcp.domain.ms.MsReturnApply;
import com.mall.chatmcp.domain.ms.MsSeckillPromotion;
import com.mall.chatmcp.domain.ms.MsSkuInfo;
import com.mall.chatmcp.domain.ms.MsSpuComment;
import com.mall.chatmcp.domain.ms.MsSpuInfo;
import com.mall.chatmcp.domain.ms.MsWareSku;
import com.mall.common.core.domain.R;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 商城模块（mall-ms）内部接口
 */
@FeignClient(contextId = "remoteMsService", value = "mall-ms")
public interface RemoteMsService {

    @GetMapping("/api/ms/pms/spu/list")
    R<List<MsSpuInfo>> listSpu(@RequestParam(value = "spuName", required = false) String spuName);

    @PostMapping("/api/ms/pms/spu/publish")
    R<Integer> publishSpu(@RequestBody Map<String, Object> body);

    @GetMapping("/api/ms/oms/order/bySn/{orderSn}")
    R<MsOrder> getOrderBySn(@PathVariable("orderSn") String orderSn);

    @PutMapping("/api/ms/oms/order/deliver")
    R<Boolean> deliverOrder(@RequestBody Map<String, Object> body);

    @GetMapping("/api/ms/wms/sku/find")
    R<MsWareSku> findWareSku(@RequestParam("skuId") Long skuId, @RequestParam("wareId") Long wareId);

    @PutMapping("/api/ms/wms/sku/stock")
    R<Boolean> updateStock(@RequestBody Map<String, Object> body);

    @GetMapping("/api/ms/oms/return/list")
    R<List<MsReturnApply>> listReturnApply(@RequestParam(value = "orderSn", required = false) String orderSn);

    @GetMapping("/api/ms/oms/return/{id}")
    R<MsReturnApply> getReturnApply(@PathVariable("id") Long id);

    @PutMapping("/api/ms/oms/return/audit")
    R<Boolean> auditReturnApply(@RequestBody Map<String, Object> body);

    @GetMapping("/api/ms/sms/coupon/list")
    R<List<MsCoupon>> listCoupon(@RequestParam(value = "couponName", required = false) String couponName);

    @PostMapping("/api/ms/sms/coupon/save")
    R<Long> saveCoupon(@RequestBody Map<String, Object> body);

    @PostMapping("/api/ms/sms/coupon/delete")
    R<Integer> deleteCoupons(@RequestBody Map<String, Object> body);

    @PutMapping("/api/ms/oms/order/close")
    R<Boolean> closeOrder(@RequestBody Map<String, Object> body);

    @PostMapping("/api/ms/wms/purchase/create")
    R<Long> createPurchase(@RequestBody Map<String, Object> body);

    @GetMapping("/api/ms/sms/seckill/promotion/list")
    R<List<MsSeckillPromotion>> listPromotions(@RequestParam(value = "title", required = false) String title);

    @PostMapping("/api/ms/sms/seckill/promotion/save")
    R<Long> savePromotion(@RequestBody Map<String, Object> body);

    @PostMapping("/api/ms/sms/seckill/promotion/delete")
    R<Integer> deletePromotions(@RequestBody Map<String, Object> body);

    @GetMapping("/api/ms/ums/member/list")
    R<List<MsMember>> listMember(@RequestParam(value = "username", required = false) String username);

    @GetMapping("/api/ms/ums/member/{id}")
    R<MsMember> getMember(@PathVariable("id") Long id);

    @PutMapping("/api/ms/ums/member/update")
    R<Boolean> updateMember(@RequestBody Map<String, Object> body);

    @GetMapping("/api/ms/pms/sku/list")
    R<List<MsSkuInfo>> listSku(@RequestParam(value = "skuName", required = false) String skuName);

    @PostMapping("/api/ms/pms/sku/save")
    R<Long> saveSku(@RequestBody Map<String, Object> body);

    @PostMapping("/api/ms/pms/sku/delete")
    R<Integer> deleteSkus(@RequestBody Map<String, Object> body);

    @GetMapping("/api/ms/pms/brand/list")
    R<List<MsBrand>> listBrand(@RequestParam(value = "name", required = false) String name);

    @PostMapping("/api/ms/pms/brand/save")
    R<Long> saveBrand(@RequestBody Map<String, Object> body);

    @PostMapping("/api/ms/pms/brand/delete")
    R<Integer> deleteBrands(@RequestBody Map<String, Object> body);

    @GetMapping("/api/ms/pms/category/list")
    R<List<MsCategory>> listCategory(@RequestParam(value = "name", required = false) String name);

    @GetMapping("/api/ms/pms/category/{id}")
    R<MsCategory> getCategory(@PathVariable("id") Long id);

    @PostMapping("/api/ms/pms/category/save")
    R<Long> saveCategory(@RequestBody Map<String, Object> body);

    @PostMapping("/api/ms/pms/category/delete")
    R<Integer> deleteCategories(@RequestBody Map<String, Object> body);

    @GetMapping("/api/ms/pms/comment/{id}")
    R<MsSpuComment> getComment(@PathVariable("id") Long id);

    @PutMapping("/api/ms/pms/comment/update")
    R<Boolean> updateComment(@RequestBody Map<String, Object> body);

    @PostMapping("/api/ms/pms/comment/reply")
    R<Long> replyComment(@RequestBody Map<String, Object> body);

    @PostMapping("/api/ms/pms/comment/delete")
    R<Integer> deleteComments(@RequestBody Map<String, Object> body);
}
