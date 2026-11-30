package com.mall.system.api;

import com.mall.common.core.domain.R;
import com.mall.common.core.web.controller.BaseController;
import com.mall.common.security.annotation.InnerAuth;
import com.mall.system.api.domain.SysNotice;
import com.mall.system.service.ISysNoticeReadService;
import com.mall.system.service.ISysNoticeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notice")
public class SysNoticeApi extends BaseController {

    @Autowired
    private ISysNoticeService noticeService;

    @Autowired
    private ISysNoticeReadService noticeReadService;

    @PostMapping("/list")
    @InnerAuth
    public R<List<SysNotice>> getNoticeList(@RequestBody SysNotice notice) {
        List<SysNotice> notices = noticeService.selectNoticeList(notice);
        return R.ok(notices);
    }

    @GetMapping("/{noticeId}")
    @InnerAuth
    public R<SysNotice> getNoticeById(@PathVariable("noticeId") Long noticeId) {
        SysNotice notice = noticeService.selectNoticeById(noticeId);
        return R.ok(notice);
    }

    @PostMapping("/add")
    @InnerAuth
    public R<Boolean> addNotice(@RequestBody SysNotice notice) {
        return R.ok(noticeService.insertNotice(notice) > 0);
    }

    @PutMapping("/update")
    @InnerAuth
    public R<Boolean> updateNotice(@RequestBody SysNotice notice) {
        return R.ok(noticeService.updateNotice(notice) > 0);
    }

    @DeleteMapping("/{noticeId}")
    @InnerAuth
    public R<Boolean> deleteNotice(@PathVariable("noticeId") Long noticeId) {
        return R.ok(noticeService.deleteNoticeById(noticeId) > 0);
    }

    /**
     * 查询某用户未读公告数量
     */
    @GetMapping("/read/unreadCount/{userId}")
    @InnerAuth
    public R<Integer> unreadCount(@PathVariable("userId") Long userId) {
        return R.ok(noticeReadService.selectUnreadCount(userId));
    }

    /**
     * 查询公告列表并标记该用户已读状态
     */
    @GetMapping("/read/listWithStatus")
    @InnerAuth
    public R<List<SysNotice>> listWithReadStatus(@RequestParam("userId") Long userId,
                                                 @RequestParam(value = "limit", defaultValue = "50") int limit) {
        return R.ok(noticeReadService.selectNoticeListWithReadStatus(userId, limit));
    }

    /**
     * 标记公告已读（幂等）
     */
    @PostMapping("/read/mark")
    @InnerAuth
    public R<Boolean> markRead(@RequestParam("noticeId") Long noticeId, @RequestParam("userId") Long userId) {
        noticeReadService.markRead(noticeId, userId);
        return R.ok(true);
    }

    /**
     * 查询已阅读某公告的用户列表
     */
    @GetMapping("/read/users/{noticeId}")
    @InnerAuth
    public R<List<Map<String, Object>>> readUsers(@PathVariable("noticeId") Long noticeId,
                                                  @RequestParam(value = "searchValue", required = false) String searchValue) {
        return R.ok(noticeReadService.selectReadUsersByNoticeId(noticeId, searchValue));
    }

}