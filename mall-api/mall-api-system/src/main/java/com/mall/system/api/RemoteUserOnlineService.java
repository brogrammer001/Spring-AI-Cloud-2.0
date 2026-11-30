package com.mall.system.api;

import com.mall.common.core.constant.ServiceNameConstants;
import com.mall.common.core.domain.R;
import com.mall.system.api.domain.SysUserOnline;
import com.mall.system.api.factory.RemoteUserOnlineFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 在线用户服务
 *
 * @author mall
 */
@FeignClient(contextId = "remoteUserOnlineService", value = ServiceNameConstants.SYSTEM_SERVICE, fallbackFactory = RemoteUserOnlineFallbackFactory.class)
public interface RemoteUserOnlineService {

    @PostMapping("/api/online/list")
    public R<List<SysUserOnline>> getOnlineList(@RequestBody SysUserOnline query);

    /**
     * 强退指定会话
     *
     * @param tokenId 会话编号
     * @return 结果
     */
    @DeleteMapping("/api/online/{tokenId}")
    public R<Boolean> forceLogout(@PathVariable("tokenId") String tokenId);
}
