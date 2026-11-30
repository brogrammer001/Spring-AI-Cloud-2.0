package com.mall.system.api.factory;

import com.mall.common.core.domain.R;
import com.mall.system.api.RemoteUserOnlineService;
import com.mall.system.api.domain.SysUserOnline;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 在线用户服务降级处理
 *
 * @author mall
 */
@Component
public class RemoteUserOnlineFallbackFactory implements FallbackFactory<RemoteUserOnlineService>
{
    private static final Logger log = LoggerFactory.getLogger(RemoteUserOnlineFallbackFactory.class);

    @Override
    public RemoteUserOnlineService create(Throwable throwable)
    {
        log.error("在线用户服务调用失败:{}", throwable.getMessage());
        return new RemoteUserOnlineService()
        {
            @Override
            public R<List<SysUserOnline>> getOnlineList(SysUserOnline query) {
                return R.fail("查询在线用户失败:" + throwable.getMessage());
            }

            @Override
            public R<Boolean> forceLogout(String tokenId) {
                return R.fail("强退用户失败:" + throwable.getMessage());
            }
        };
    }
}
