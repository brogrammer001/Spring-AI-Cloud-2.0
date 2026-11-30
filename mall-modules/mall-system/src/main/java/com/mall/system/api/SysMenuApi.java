package com.mall.system.api;

import com.mall.common.core.domain.R;
import com.mall.common.core.web.controller.BaseController;
import com.mall.common.security.annotation.InnerAuth;
import com.mall.system.api.domain.SysMenu;
import com.mall.system.service.ISysMenuService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/menu")
public class SysMenuApi extends BaseController {

    @Autowired
    private ISysMenuService menuService;

    @PostMapping("/getMenuByParam")
    @InnerAuth
    public R<List<SysMenu>> getMenuByParam(@RequestBody SysMenu menu) {
        Long userId = 1L;
        List<SysMenu> menus = menuService.selectMenuList(menu, userId);
        return R.ok(menus);
    }

    @GetMapping("/{menuId}")
    @InnerAuth
    public R<SysMenu> getMenuById(@PathVariable("menuId") Long menuId) {
        return R.ok(menuService.selectMenuById(menuId));
    }

    @PostMapping("/add")
    @InnerAuth
    public R<Boolean> addMenu(@RequestBody SysMenu menu) {
        if (!menuService.checkMenuNameUnique(menu)) {
            return R.fail("新增菜单'" + menu.getMenuName() + "'失败，菜单名称已存在");
        }
        if (!menuService.checkRouteConfigUnique(menu)) {
            return R.fail("新增菜单'" + menu.getMenuName() + "'失败，路由配置已存在");
        }
        return R.ok(menuService.insertMenu(menu) > 0);
    }

    @PutMapping("/update")
    @InnerAuth
    public R<Boolean> updateMenu(@RequestBody SysMenu menu) {
        if (!menuService.checkMenuNameUnique(menu)) {
            return R.fail("修改菜单'" + menu.getMenuName() + "'失败，菜单名称已存在");
        }
        if (menuService.checkParentCycle(menu)) {
            return R.fail("修改菜单'" + menu.getMenuName() + "'失败，上级菜单不能选择自己或自己的子菜单");
        }
        if (!menuService.checkRouteConfigUnique(menu)) {
            return R.fail("修改菜单'" + menu.getMenuName() + "'失败，路由配置已存在");
        }
        return R.ok(menuService.updateMenu(menu) > 0);
    }

    @DeleteMapping("/{menuId}")
    @InnerAuth
    public R<Boolean> deleteMenu(@PathVariable("menuId") Long menuId) {
        if (menuService.hasChildByMenuId(menuId)) {
            return R.fail("存在子菜单,不允许删除");
        }
        if (menuService.checkMenuExistRole(menuId)) {
            return R.fail("菜单已分配,不允许删除");
        }
        return R.ok(menuService.deleteMenuById(menuId) > 0);
    }
}
