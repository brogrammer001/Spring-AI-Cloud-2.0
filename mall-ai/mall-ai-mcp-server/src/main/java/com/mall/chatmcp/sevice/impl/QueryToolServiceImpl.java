package com.mall.chatmcp.sevice.impl;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.system.api.RemoteConfigService;
import com.mall.system.api.RemoteDeptService;
import com.mall.system.api.RemoteDictService;
import com.mall.system.api.RemoteJobService;
import com.mall.system.api.RemoteLogQueryService;
import com.mall.system.api.RemoteNoticeService;
import com.mall.system.api.RemotePostService;
import com.mall.system.api.RemoteRoleService;
import com.mall.system.api.RemoteUserOnlineService;
import com.mall.system.api.RemoteUserService;
import com.mall.system.api.domain.SysConfig;
import com.mall.system.api.domain.SysDept;
import com.mall.system.api.domain.SysDictData;
import com.mall.system.api.domain.SysDictType;
import com.mall.system.api.domain.SysJob;
import com.mall.system.api.domain.SysJobLog;
import com.mall.system.api.domain.SysLogininfor;
import com.mall.system.api.domain.SysNotice;
import com.mall.system.api.domain.SysOperLog;
import com.mall.system.api.domain.SysPost;
import com.mall.system.api.domain.SysRole;
import com.mall.system.api.domain.SysUser;
import com.mall.system.api.domain.SysUserOnline;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.text.SimpleDateFormat;

/**
 * 系统数据查询工具（只读，不需要确认流程）。
 * <p>查询结果返回给大模型，由大模型总结后回复用户；用户相关敏感字段（密码）已剔除。</p>
 */
@Service
public class QueryToolServiceImpl extends BaseToolServiceImpl {

    /** 默认返回条数上限 */
    private static final int DEFAULT_LIMIT = 20;

    /** 单次查询最大返回条数，防止超大列表撑爆上下文 */
    private static final int MAX_LIMIT = 200;

    /** 单个文本字段最大长度（如日志入参/结果/异常堆栈），超出截断，防止撑爆模型上下文 */
    private static final int MAX_TEXT_LEN = 300;

    @Autowired
    private RemoteUserService remoteUserService;

    @Autowired
    private RemoteRoleService remoteRoleService;

    @Autowired
    private RemoteDeptService remoteDeptService;

    @Autowired
    private RemoteDictService remoteDictService;

    @Autowired
    private RemoteConfigService remoteConfigService;

    @Autowired
    private RemoteNoticeService remoteNoticeService;

    @Autowired
    private RemotePostService remotePostService;

    @Autowired
    private RemoteJobService remoteJobService;

    @Autowired
    private RemoteLogQueryService remoteLogQueryService;

    @Autowired
    private RemoteUserOnlineService remoteUserOnlineService;

    private final ObjectMapper objectMapper = new ObjectMapper()
        .setDefaultPropertyInclusion(JsonInclude.Include.NON_NULL);

    @Tool(name = "查询用户", description = "查询用户列表。可选筛选：用户名、手机号、账号状态、部门名称。返回用户数据（不含密码）。 [JSON]")
    public AjaxResult queryUsers(
        @ToolParam(required = false, description = "用户名，模糊匹配") String userName,
        @ToolParam(required = false, description = "手机号码，模糊匹配") String phonenumber,
        @ToolParam(required = false, description = "账号状态：0=正常 1=停用") String status,
        @ToolParam(required = false, description = "部门名称，精确匹配，如 研发部") String deptName,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            SysUser query = new SysUser();
            query.setUserName(userName);
            query.setPhonenumber(phonenumber);
            query.setStatus(status);
            if (deptName != null && !deptName.isBlank()) {
                Long deptId = resolveDeptIdByName(deptName);
                if (deptId == null) {
                    return AjaxResult.error("部门不存在或存在多个同名部门：" + deptName);
                }
                query.setDeptId(deptId);
            }
            R<List<SysUser>> result = remoteUserService.getUserList(query);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<SysUser> users = result.getData() != null ? result.getData() : List.of();
            int lim = resolveLimit(limit);
            List<Map<String, Object>> data = toMaps(users.stream().limit(lim).toList(), "password");
            return listResult("用户", data, users.size(), lim);
        }, "查询用户列表");
    }

    @Tool(name = "查询角色", description = "查询角色列表。可选筛选：角色名称、状态。 [JSON]")
    public AjaxResult queryRoles(
        @ToolParam(required = false, description = "角色名称，模糊匹配") String roleName,
        @ToolParam(required = false, description = "状态：0=正常 1=停用") String status,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            SysRole query = new SysRole();
            query.setRoleName(roleName);
            query.setStatus(status);
            R<List<SysRole>> result = remoteRoleService.getRoleList(query);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<SysRole> roles = result.getData() != null ? result.getData() : List.of();
            int lim = resolveLimit(limit);
            List<Map<String, Object>> data = toMaps(roles.stream().limit(lim).toList());
            return listResult("角色", data, roles.size(), lim);
        }, "查询角色列表");
    }

    @Tool(name = "查询部门", description = "查询部门列表。可选筛选：部门名称、状态。 [JSON]")
    public AjaxResult queryDepts(
        @ToolParam(required = false, description = "部门名称，模糊匹配") String deptName,
        @ToolParam(required = false, description = "状态：0=正常 1=停用") String status,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            SysDept query = new SysDept();
            query.setDeptName(deptName);
            query.setStatus(status);
            R<List<SysDept>> result = remoteDeptService.getDeptList(query);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<SysDept> depts = result.getData() != null ? result.getData() : List.of();
            // 部门默认全量返回（仍受 MAX_LIMIT 保护），避免截断导致组织树不完整
            int lim = resolveLimit(limit, MAX_LIMIT);
            List<Map<String, Object>> data = toMaps(depts.stream().limit(lim).toList());
            return listResult("部门", data, depts.size(), lim);
        }, "查询部门列表");
    }

    @Tool(name = "查询字典类型", description = "查询字典类型列表。可选筛选：字典名称、状态。 [JSON]")
    public AjaxResult queryDictTypes(
        @ToolParam(required = false, description = "字典名称，模糊匹配") String dictName,
        @ToolParam(required = false, description = "状态：0=正常 1=停用") String status,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            SysDictType query = new SysDictType();
            query.setDictName(dictName);
            query.setStatus(status);
            R<List<SysDictType>> result = remoteDictService.getDictTypeList(query);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<SysDictType> dictTypes = result.getData() != null ? result.getData() : List.of();
            int lim = resolveLimit(limit);
            List<Map<String, Object>> data = toMaps(dictTypes.stream().limit(lim).toList());
            return listResult("字典类型", data, dictTypes.size(), lim);
        }, "查询字典类型列表");
    }

    @Tool(name = "查询字典数据", description = "查询指定字典类型下的字典数据。参数：字典类型编码(dictType)必填，可选筛选字典标签。 [JSON]")
    public AjaxResult queryDictDatas(
        @ToolParam(description = "字典类型编码，如 sys_user_sex") String dictType,
        @ToolParam(required = false, description = "字典标签，模糊匹配") String dictLabel,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            if (dictType == null || dictType.isBlank()) {
                return AjaxResult.error("查询字典数据必须提供字典类型编码(dictType)");
            }
            SysDictData query = new SysDictData();
            query.setDictType(dictType);
            query.setDictLabel(dictLabel);
            R<List<SysDictData>> result = remoteDictService.getDictDataList(query);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<SysDictData> dictDatas = result.getData() != null ? result.getData() : List.of();
            int lim = resolveLimit(limit);
            List<Map<String, Object>> data = toMaps(dictDatas.stream().limit(lim).toList());
            return listResult("字典数据", data, dictDatas.size(), lim);
        }, "查询字典数据列表");
    }

    @Tool(name = "查询参数配置", description = "查询系统参数配置列表。可选筛选：参数名称、参数键名。 [JSON]")
    public AjaxResult queryConfigs(
        @ToolParam(required = false, description = "参数名称，模糊匹配") String configName,
        @ToolParam(required = false, description = "参数键名，模糊匹配") String configKey,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            SysConfig query = new SysConfig();
            query.setConfigName(configName);
            query.setConfigKey(configKey);
            R<List<SysConfig>> result = remoteConfigService.getConfigList(query);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<SysConfig> configs = result.getData() != null ? result.getData() : List.of();
            int lim = resolveLimit(limit);
            List<Map<String, Object>> data = toMaps(configs.stream().limit(lim).toList());
            return listResult("参数配置", data, configs.size(), lim);
        }, "查询参数配置列表");
    }

    @Tool(name = "查询公告", description = "查询通知公告列表。可选筛选：公告标题、公告类型。 [JSON]")
    public AjaxResult queryNotices(
        @ToolParam(required = false, description = "公告标题，模糊匹配") String noticeTitle,
        @ToolParam(required = false, description = "公告类型：1=通知 2=公告") String noticeType,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            SysNotice query = new SysNotice();
            query.setNoticeTitle(noticeTitle);
            query.setNoticeType(noticeType);
            R<List<SysNotice>> result = remoteNoticeService.getNoticeList(query);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<SysNotice> notices = result.getData() != null ? result.getData() : List.of();
            int lim = resolveLimit(limit);
            List<Map<String, Object>> data = toMaps(notices.stream().limit(lim).toList());
            return listResult("通知公告", data, notices.size(), lim);
        }, "查询通知公告列表");
    }

    @Tool(name = "查询岗位", description = "查询岗位列表。可选筛选：岗位名称、状态。 [JSON]")
    public AjaxResult queryPosts(
        @ToolParam(required = false, description = "岗位名称，模糊匹配") String postName,
        @ToolParam(required = false, description = "状态：0=正常 1=停用") String status,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            SysPost query = new SysPost();
            query.setPostName(postName);
            query.setStatus(status);
            R<List<SysPost>> result = remotePostService.getPostList(query);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<SysPost> posts = result.getData() != null ? result.getData() : List.of();
            int lim = resolveLimit(limit);
            List<Map<String, Object>> data = toMaps(posts.stream().limit(lim).toList());
            return listResult("岗位", data, posts.size(), lim);
        }, "查询岗位列表");
    }

    @Tool(name = "查询定时任务", description = "查询定时任务列表。可选筛选：任务名称、状态。 [JSON]")
    public AjaxResult queryJobs(
        @ToolParam(required = false, description = "任务名称，模糊匹配") String jobName,
        @ToolParam(required = false, description = "状态：0=正常 1=暂停") String status,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            SysJob query = new SysJob();
            query.setJobName(jobName);
            query.setStatus(status);
            R<List<SysJob>> result = remoteJobService.getJobList(query);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<SysJob> jobs = result.getData() != null ? result.getData() : List.of();
            int lim = resolveLimit(limit);
            List<Map<String, Object>> data = toMaps(jobs.stream().limit(lim).toList());
            return listResult("定时任务", data, jobs.size(), lim);
        }, "查询定时任务列表");
    }

    @Tool(name = "查询调度日志", description = "查询定时任务调度日志。可选筛选：任务名称、执行状态。 [JSON]")
    public AjaxResult queryJobLogs(
        @ToolParam(required = false, description = "任务名称，模糊匹配") String jobName,
        @ToolParam(required = false, description = "执行状态：0=成功 1=失败") String status,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            SysJobLog query = new SysJobLog();
            query.setJobName(jobName);
            query.setStatus(status);
            R<List<SysJobLog>> result = remoteJobService.getJobLogList(query);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<SysJobLog> jobLogs = result.getData() != null ? result.getData() : List.of();
            int lim = resolveLimit(limit);
            List<Map<String, Object>> data = toMaps(jobLogs.stream().limit(lim).toList());
            return listResult("任务调度日志", data, jobLogs.size(), lim);
        }, "查询任务调度日志");
    }

    @Tool(name = "查询操作日志", description = "查询系统操作日志。可选筛选：操作模块、操作人、状态。 [JSON]")
    public AjaxResult queryOperLogs(
        @ToolParam(required = false, description = "操作模块标题，模糊匹配") String title,
        @ToolParam(required = false, description = "操作人员账号，模糊匹配") String operName,
        @ToolParam(required = false, description = "操作状态：0=成功 1=失败") Integer status,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            SysOperLog query = new SysOperLog();
            query.setTitle(title);
            query.setOperName(operName);
            query.setStatus(status);
            R<List<SysOperLog>> result = remoteLogQueryService.getOperLogList(query);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<SysOperLog> operLogs = result.getData() != null ? result.getData() : List.of();
            int lim = resolveLimit(limit);
            List<Map<String, Object>> data = toMaps(operLogs.stream().limit(lim).toList());
            return listResult("操作日志", data, operLogs.size(), lim);
        }, "查询操作日志");
    }

    @Tool(name = "查询登录日志", description = "查询用户登录日志。可选筛选：用户名、登录IP、登录状态。 [JSON]")
    public AjaxResult queryLoginInfos(
        @ToolParam(required = false, description = "用户名，模糊匹配") String userName,
        @ToolParam(required = false, description = "登录IP地址，模糊匹配") String ipaddr,
        @ToolParam(required = false, description = "登录状态：0=成功 1=失败") String status,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            SysLogininfor query = new SysLogininfor();
            query.setUserName(userName);
            query.setIpaddr(ipaddr);
            query.setStatus(status);
            R<List<SysLogininfor>> result = remoteLogQueryService.getLogininforList(query);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<SysLogininfor> loginInfos = result.getData() != null ? result.getData() : List.of();
            int lim = resolveLimit(limit);
            List<Map<String, Object>> data = toMaps(loginInfos.stream().limit(lim).toList());
            return listResult("登录日志", data, loginInfos.size(), lim);
        }, "查询登录日志");
    }

    @Tool(name = "查询在线用户", description = "查询当前在线用户列表。可选筛选：登录IP、用户名。返回会话编号(tokenId)、登录地点、浏览器等信息。 [JSON]")
    public AjaxResult queryOnlineUsers(
        @ToolParam(required = false, description = "登录IP地址，模糊匹配") String ipaddr,
        @ToolParam(required = false, description = "用户名，模糊匹配") String userName,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            SysUserOnline query = new SysUserOnline();
            query.setIpaddr(ipaddr);
            query.setUserName(userName);
            R<List<SysUserOnline>> result = remoteUserOnlineService.getOnlineList(query);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<SysUserOnline> onlineUsers = result.getData() != null ? result.getData() : List.of();
            int lim = resolveLimit(limit);
            List<Map<String, Object>> data = toMaps(onlineUsers.stream().limit(lim).toList());
            return listResult("在线用户", data, onlineUsers.size(), lim);
        }, "查询在线用户列表");
    }

    @Tool(name = "查询用户公告", description = "查询某用户收到的公告及已读状态（含未读数量统计）。参数：用户名(userName)必填。 [JSON]")
    public AjaxResult queryUserNotices(
        @ToolParam(description = "用户名，精确匹配") String userName,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            if (userName == null || userName.isBlank()) {
                return AjaxResult.error("查询用户公告必须提供用户名(userName)");
            }
            Long userId = resolveUserIdByName(userName);
            if (userId == null) {
                return AjaxResult.error("用户不存在：" + userName);
            }
            int lim = resolveLimit(limit);
            R<List<SysNotice>> result = remoteNoticeService.getNoticeListWithReadStatus(userId, lim);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            R<Integer> unreadResult = remoteNoticeService.getUnreadCount(userId);
            int unreadCount = unreadResult.getCode() == R.SUCCESS && unreadResult.getData() != null
                ? unreadResult.getData() : 0;
            List<SysNotice> notices = result.getData() != null ? result.getData() : List.of();
            List<Map<String, Object>> data = toMaps(notices);
            return AjaxResult.success("用户「" + userName + "」共有 " + unreadCount + " 条未读公告，共查询到 "
                + notices.size() + " 条公告（isRead 标记已读状态）", data);
        }, "查询用户公告列表");
    }

    @Tool(name = "查询公告已读名单", description = "查询某公告的已读用户名单。参数：公告ID(noticeId)或公告标题(noticeTitle)。 [JSON]")
    public AjaxResult queryNoticeReadUsers(
        @ToolParam(required = false, description = "公告ID，优先使用") Long noticeId,
        @ToolParam(required = false, description = "公告标题，模糊匹配") String noticeTitle,
        @ToolParam(required = false, description = "返回条数上限，默认20，最大200") Integer limit) {
        return executeWithErrorHandling(() -> {
            Long resolvedId = noticeId;
            String title = null;
            if (resolvedId == null) {
                if (noticeTitle == null || noticeTitle.isBlank()) {
                    return AjaxResult.error("查询公告已读用户必须提供公告ID(noticeId)或公告标题(noticeTitle)");
                }
                SysNotice query = new SysNotice();
                query.setNoticeTitle(noticeTitle);
                R<List<SysNotice>> noticesResult = remoteNoticeService.getNoticeList(query);
                List<SysNotice> notices = noticesResult.getCode() == R.SUCCESS && noticesResult.getData() != null
                    ? noticesResult.getData() : List.of();
                if (notices.isEmpty()) {
                    return AjaxResult.error("公告不存在：" + noticeTitle);
                }
                if (notices.size() > 1) {
                    return AjaxResult.error("查询到 " + notices.size() + " 个匹配公告，请提供公告ID(noticeId)以精确定位");
                }
                resolvedId = notices.getFirst().getNoticeId();
                title = notices.getFirst().getNoticeTitle();
            }
            R<List<Map<String, Object>>> result = remoteNoticeService.getNoticeReadUsers(resolvedId, null);
            if (result.getCode() != R.SUCCESS) {
                return AjaxResult.error(result.getMsg());
            }
            List<Map<String, Object>> readUsers = result.getData() != null ? result.getData() : List.of();
            int lim = resolveLimit(limit);
            List<Map<String, Object>> data = readUsers.stream().limit(lim).toList();
            String msg = "公告" + (title != null ? "「" + title + "」" : "(ID:" + resolvedId + ")")
                + "共有 " + readUsers.size() + " 人已读";
            if (readUsers.size() > lim) {
                msg += "，已返回前 " + lim + " 条";
            }
            return AjaxResult.success(msg, data);
        }, "查询公告已读用户");
    }

    /** 解析返回条数上限：默认 DEFAULT_LIMIT，超过 MAX_LIMIT 截断 */
    private int resolveLimit(Integer limit) {
        return resolveLimit(limit, DEFAULT_LIMIT);
    }

    /** 解析返回条数上限：允许调用方指定默认值，超过 MAX_LIMIT 截断 */
    private int resolveLimit(Integer limit, int defaultLimit) {
        if (limit == null || limit <= 0) {
            return defaultLimit;
        }
        return Math.min(limit, MAX_LIMIT);
    }

    /**
     * 记录转 Map，供大模型读取：
     * 1. 剔除 null 值与指定敏感字段（如密码）
     * 2. Date 值格式化为字符串，loginTime（epoch 毫秒）转为可读时间，避免序列化格式不可控
     * 3. 超长文本截断（日志入参/返回结果/异常堆栈等），防止撑爆模型上下文
     */
    private List<Map<String, Object>> toMaps(List<?> records, String... removeKeys) {
        List<Map<String, Object>> list = new ArrayList<>();
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        for (Object record : records) {
            Map<String, Object> map = objectMapper.convertValue(record, new TypeReference<>() {});
            for (String key : removeKeys) {
                map.remove(key);
            }
            map.values().removeIf(Objects::isNull);
            for (Map.Entry<String, Object> entry : map.entrySet()) {
                Object value = entry.getValue();
                if (value instanceof Date date) {
                    entry.setValue(dateFormat.format(date));
                } else if ("loginTime".equals(entry.getKey()) && value instanceof Number epoch) {
                    entry.setValue(dateFormat.format(new Date(epoch.longValue())));
                } else if (value instanceof String s && s.length() > MAX_TEXT_LEN) {
                    entry.setValue(s.substring(0, MAX_TEXT_LEN) + "...[已截断]");
                }
            }
            list.add(map);
        }
        return list;
    }

    /** 查询结果汇总：总条数写入 msg，超过上限时提示已截断 */
    private AjaxResult listResult(String entity, List<Map<String, Object>> data, int total, int limit) {
        String msg = "共查询到 " + total + " 条" + entity;
        if (total > limit) {
            msg += "，已返回前 " + limit + " 条";
        }
        return AjaxResult.success(msg, data);
    }

    /** 按用户名精确解析用户ID，找不到返回 null */
    private Long resolveUserIdByName(String userName) {
        SysUser query = new SysUser();
        query.setUserName(userName);
        R<List<SysUser>> result = remoteUserService.getUserList(query);
        if (result.getCode() == R.SUCCESS && result.getData() != null) {
            return result.getData().stream()
                .filter(u -> userName.equals(u.getUserName()))
                .map(SysUser::getUserId)
                .findFirst()
                .orElse(null);
        }
        return null;
    }

    /** 按部门名称精确解析部门ID，找不到或存在多个同名部门时返回 null */
    private Long resolveDeptIdByName(String deptName) {
        SysDept query = new SysDept();
        query.setDeptName(deptName);
        R<List<SysDept>> result = remoteDeptService.getDeptList(query);
        if (result.getCode() == R.SUCCESS && result.getData() != null) {
            List<SysDept> matched = result.getData().stream()
                .filter(d -> deptName.equals(d.getDeptName()))
                .toList();
            if (matched.size() == 1) {
                return matched.getFirst().getDeptId();
            }
        }
        return null;
    }
}
