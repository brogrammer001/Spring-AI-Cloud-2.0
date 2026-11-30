package com.mall.system.api;

import com.mall.common.core.constant.CacheConstants;
import com.mall.common.core.domain.R;
import com.mall.common.core.utils.StringUtils;
import com.mall.common.core.web.controller.BaseController;
import com.mall.common.redis.service.RedisService;
import com.mall.common.security.annotation.InnerAuth;
import com.mall.system.api.domain.SysUserOnline;
import com.mall.system.api.model.LoginUser;
import com.mall.system.service.ISysUserOnlineService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * 在线用户内部接口（供 mall-ai-mcp-server 通过 Feign 调用）
 */
@RestController
@RequestMapping("/api/online")
public class SysUserOnlineApi extends BaseController {

    @Autowired
    private ISysUserOnlineService userOnlineService;

    @Autowired
    private RedisService redisService;

    @PostMapping("/list")
    @InnerAuth
    public R<List<SysUserOnline>> list(@RequestBody(required = false) SysUserOnline query) {
        String ipaddr = query != null ? query.getIpaddr() : null;
        String userName = query != null ? query.getUserName() : null;
        Collection<String> keys = redisService.keys(CacheConstants.LOGIN_TOKEN_KEY + "*");
        List<SysUserOnline> userOnlineList = new ArrayList<>();
        for (String key : keys) {
            LoginUser user = redisService.getCacheObject(key);
            if (StringUtils.isNotEmpty(ipaddr) && StringUtils.isNotEmpty(userName)) {
                userOnlineList.add(userOnlineService.selectOnlineByInfo(ipaddr, userName, user));
            } else if (StringUtils.isNotEmpty(ipaddr)) {
                userOnlineList.add(userOnlineService.selectOnlineByIpaddr(ipaddr, user));
            } else if (StringUtils.isNotEmpty(userName)) {
                userOnlineList.add(userOnlineService.selectOnlineByUserName(userName, user));
            } else {
                userOnlineList.add(userOnlineService.loginUserToUserOnline(user));
            }
        }
        Collections.reverse(userOnlineList);
        userOnlineList.removeAll(Collections.singleton(null));
        return R.ok(userOnlineList);
    }

    /**
     * 强退用户
     */
    @DeleteMapping("/{tokenId}")
    @InnerAuth
    public R<Boolean> forceLogout(@PathVariable("tokenId") String tokenId) {
        redisService.deleteObject(CacheConstants.LOGIN_TOKEN_KEY + tokenId);
        return R.ok(true);
    }
}
