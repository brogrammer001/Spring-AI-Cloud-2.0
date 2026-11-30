package com.mall.system.api;

import com.mall.common.core.constant.ServiceNameConstants;
import com.mall.common.core.domain.R;
import com.mall.system.api.domain.SysMenu;
import com.mall.system.api.domain.SysMenuVo;
import com.mall.system.api.factory.RemoteMenuFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 系统服务
 *
 * @author mall
 */
@FeignClient(contextId = "remoteMenuService", value = ServiceNameConstants.SYSTEM_SERVICE, fallbackFactory = RemoteMenuFallbackFactory.class)
public interface RemoteMenuService {

    @PostMapping("/api/menu/getMenuByParam")
    public R<List<SysMenuVo>> getMenuByParam(@RequestBody SysMenuVo menu);

    @GetMapping("/api/menu/{menuId}")
    public R<SysMenu> getMenuById(@PathVariable("menuId") Long menuId);

    @PostMapping("/api/menu/add")
    public R<Boolean> addMenu(@RequestBody SysMenu menu);

    @PutMapping("/api/menu/update")
    public R<Boolean> updateMenu(@RequestBody SysMenu menu);

    @DeleteMapping("/api/menu/{menuId}")
    public R<Boolean> deleteMenu(@PathVariable("menuId") Long menuId);
}
