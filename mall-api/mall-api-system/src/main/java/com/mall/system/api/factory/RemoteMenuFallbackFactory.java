package com.mall.system.api.factory;

import com.mall.common.core.domain.R;
import com.mall.system.api.RemoteMenuService;
import com.mall.system.api.domain.SysMenu;
import com.mall.system.api.domain.SysMenuVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 菜单服务降级处理
 *
 * @author mall
 */
@Component
public class RemoteMenuFallbackFactory implements FallbackFactory<RemoteMenuService>
{
    private static final Logger log = LoggerFactory.getLogger(RemoteMenuFallbackFactory.class);

    @Override
    public RemoteMenuService create(Throwable throwable)
    {
        log.error("菜单服务调用失败:{}", throwable.getMessage());
        return new RemoteMenuService()
        {
            @Override
            public R<List<SysMenuVo>> getMenuByParam(SysMenuVo menu) {
                return R.fail("查询菜单失败:" + throwable.getMessage());
            }

            @Override
            public R<SysMenu> getMenuById(Long menuId) {
                return R.fail("查询菜单信息失败:" + throwable.getMessage());
            }

            @Override
            public R<Boolean> addMenu(SysMenu menu) {
                return R.fail("新增菜单失败:" + throwable.getMessage());
            }

            @Override
            public R<Boolean> updateMenu(SysMenu menu) {
                return R.fail("修改菜单失败:" + throwable.getMessage());
            }

            @Override
            public R<Boolean> deleteMenu(Long menuId) {
                return R.fail("删除菜单失败:" + throwable.getMessage());
            }
        };
    }
}
