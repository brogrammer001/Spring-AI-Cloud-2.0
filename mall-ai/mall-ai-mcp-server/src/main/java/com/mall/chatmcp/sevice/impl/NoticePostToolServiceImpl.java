package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.bo.SysNoticeBo;
import com.mall.chatmcp.bo.SysPostBo;
import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.system.api.RemoteNoticeService;
import com.mall.system.api.RemotePostService;
import com.mall.system.api.RemoteUserService;
import com.mall.system.api.domain.SysNotice;
import com.mall.system.api.domain.SysPost;
import com.mall.system.api.domain.SysUser;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.validation.Validator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class NoticePostToolServiceImpl extends BaseToolServiceImpl {

    @Autowired
    private RemoteNoticeService remoteNoticeService;

    @Autowired
    private RemotePostService remotePostService;

    @Autowired
    private RemoteUserService remoteUserService;

    @Autowired
    public void setValidator(Validator validator) {
        super.setValidator(validator);
    }

    @Tool(name = "公告管理", description = "通知公告的新增、修改、删除。参数包含 operationType(add/update/delete)和公告实体。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult noticeCrud(SysNoticeBo noticeBo) {
        AjaxResult gate = crudGate(noticeBo, "公告管理", "公告", OPS_CRUD, "noticeTitle");
        if (gate != null) {
            return gate;
        }
        return executeWithErrorHandling(() -> switch (noticeBo.getOperationType().toLowerCase()) {
            case "add" -> handleNoticeAdd(noticeBo);
            case "update" -> handleNoticeUpdate(noticeBo);
            case "delete" -> handleNoticeDelete(noticeBo);
            default -> AjaxResult.error("不支持的操作类型：" + noticeBo.getOperationType() + "，请使用：add、update、delete");
        }, "通知公告操作");
    }

    private AjaxResult handleNoticeAdd(SysNoticeBo noticeBo) {
        SysNotice sysNotice = new SysNotice();
        BeanUtils.copyProperties(noticeBo, sysNotice);
        R<Boolean> result = remoteNoticeService.addNotice(sysNotice);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("新增成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleNoticeUpdate(SysNoticeBo noticeBo) {
        TargetResolution target = resolveTargetId(noticeBo, noticeBo.getNoticeId(), "noticeTitle",
            "修改操作必须传入公告标题，请补充", "公告",
            () -> getNoticesByConditions(noticeBo), SysNotice::getNoticeId,
            notices -> disambiguation("查询到 " + notices.size() + " 条公告，请选择要修改的公告：",
                noticeBo, notices, SysNotice::getNoticeTitle, this::noticeLabel, null, "noticeTitle", "公告标题", false,
                List.of(refineField("noticeTitle", "公告标题"), refineField("noticeType", "公告类型"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        SysNotice sysNotice = new SysNotice();
        BeanUtils.copyProperties(noticeBo, sysNotice);
        sysNotice.setNoticeId(target.getId());
        R<Boolean> result = remoteNoticeService.updateNotice(sysNotice);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("修改成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleNoticeDelete(SysNoticeBo noticeBo) {
        if ("selectAll".equals(noticeBo.getAction())) {
            return batchNoticeCrud("delete", toNoticeBoList(noticeBo.getSelectedNames()), noticeBo.getConfirmed());
        }
        TargetResolution target = resolveTargetId(noticeBo, noticeBo.getNoticeId(), "noticeTitle",
            "删除操作必须传入公告标题，请补充", "公告",
            () -> getNoticesByConditions(noticeBo), SysNotice::getNoticeId,
            notices -> disambiguation("查询到 " + notices.size() + " 条公告，请选择要删除的公告：",
                noticeBo, notices, SysNotice::getNoticeTitle, this::noticeLabel, null, "noticeTitle", "公告标题", true,
                List.of(refineField("noticeTitle", "公告标题"),
                    refineField("noticeType", "公告类型"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        R<Boolean> result = remoteNoticeService.deleteNotice(target.getId());
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("删除成功") : AjaxResult.error(result.getMsg());
    }

    @Tool(name = "岗位管理", description = "岗位数据的新增、修改、删除。参数包含 operationType(add/update/delete)和岗位实体。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult postCrud(SysPostBo postBo) {
        AjaxResult gate = crudGate(postBo, "岗位管理", "岗位", OPS_CRUD, "postName");
        if (gate != null) {
            return gate;
        }
        return executeWithErrorHandling(() -> switch (postBo.getOperationType().toLowerCase()) {
            case "add" -> handlePostAdd(postBo);
            case "update" -> handlePostUpdate(postBo);
            case "delete" -> handlePostDelete(postBo);
            default -> AjaxResult.error("不支持的操作类型：" + postBo.getOperationType() + "，请使用：add、update、delete");
        }, "岗位操作");
    }

    private AjaxResult handlePostAdd(SysPostBo postBo) {
        SysPost sysPost = new SysPost();
        BeanUtils.copyProperties(postBo, sysPost);
        R<Boolean> result = remotePostService.addPost(sysPost);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("新增成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handlePostUpdate(SysPostBo postBo) {
        TargetResolution target = resolveTargetId(postBo, postBo.getPostId(), "postName",
            "修改操作必须传入岗位名称，请补充", "岗位",
            () -> getPostsByConditions(postBo), SysPost::getPostId,
            posts -> disambiguation("查询到 " + posts.size() + " 个岗位，请选择要修改的岗位：",
                postBo, posts, SysPost::getPostName, this::postLabel, null, "postName", "岗位名称", false,
                List.of(refineField("postName", "岗位名称"), refineField("postCode", "岗位编码"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        SysPost sysPost = new SysPost();
        BeanUtils.copyProperties(postBo, sysPost);
        sysPost.setPostId(target.getId());
        R<Boolean> result = remotePostService.updatePost(sysPost);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("修改成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handlePostDelete(SysPostBo postBo) {
        if ("selectAll".equals(postBo.getAction())) {
            return batchPostCrud("delete", toPostBoList(postBo.getSelectedNames()), postBo.getConfirmed());
        }
        TargetResolution target = resolveTargetId(postBo, postBo.getPostId(), "postName",
            "删除操作必须传入岗位名称，请补充", "岗位",
            () -> getPostsByConditions(postBo), SysPost::getPostId,
            posts -> disambiguation("查询到 " + posts.size() + " 个岗位，请选择要删除的岗位：",
                postBo, posts, SysPost::getPostName, this::postLabel, null, "postName", "岗位名称", true,
                List.of(refineField("postName", "岗位名称"),
                    refineField("postCode", "岗位编码"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        R<Boolean> result = remotePostService.deletePost(target.getId());
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("删除成功") : AjaxResult.error(result.getMsg());
    }

    private String noticeLabel(SysNotice n) {
        return "标题：" + n.getNoticeTitle()
            + "，类型：" + n.getNoticeType()
            + "，状态：" + ("0".equals(n.getStatus()) ? "正常" : "关闭");
    }

    private String postLabel(SysPost p) {
        return "岗位名称：" + p.getPostName()
            + "，编码：" + p.getPostCode()
            + "，状态：" + ("0".equals(p.getStatus()) ? "正常" : "停用");
    }

    private String formatNoticeList(List<SysNotice> notices) {
        StringBuilder sb = new StringBuilder();
        for (SysNotice n : notices) {
            sb.append(String.format("[标题:%s, 类型:%s, 状态:%s] ", n.getNoticeTitle(), n.getNoticeType(),
                    "0".equals(n.getStatus()) ? "正常" : "关闭"));
        }
        return sb.toString();
    }

    private String formatPostList(List<SysPost> posts) {
        StringBuilder sb = new StringBuilder();
        for (SysPost p : posts) {
            sb.append(String.format("[岗位名称:%s, 编码:%s, 状态:%s] ", p.getPostName(), p.getPostCode(),
                    "0".equals(p.getStatus()) ? "正常" : "停用"));
        }
        return sb.toString();
    }

    private List<SysNotice> getNoticesByConditions(SysNoticeBo noticeBo) {
        SysNotice query = new SysNotice();
        if (noticeBo.getNoticeTitle() != null && !noticeBo.getNoticeTitle().isEmpty()) {
            query.setNoticeTitle(noticeBo.getNoticeTitle());
        }
        if (noticeBo.getNoticeType() != null && !noticeBo.getNoticeType().isEmpty()) {
            query.setNoticeType(noticeBo.getNoticeType());
        }
        R<List<SysNotice>> result = remoteNoticeService.getNoticeList(query);
        if (result.getCode() == 200 && result.getData() != null) {
            return result.getData();
        }
        return List.of();
    }

    private List<SysPost> getPostsByConditions(SysPostBo postBo) {
        SysPost query = new SysPost();
        if (postBo.getPostName() != null && !postBo.getPostName().isEmpty()) {
            query.setPostName(postBo.getPostName());
        }
        if (postBo.getPostCode() != null && !postBo.getPostCode().isEmpty()) {
            query.setPostCode(postBo.getPostCode());
        }
        R<List<SysPost>> result = remotePostService.getPostList(query);
        if (result.getCode() == 200 && result.getData() != null) {
            return result.getData();
        }
        return List.of();
    }

    @Tool(name = "批量公告管理", description = "批量新增、修改、删除通知公告。operationType：add 新增 / update 修改 / delete 删除；noticeList：公告列表。新增需填公告标题、公告类型、公告内容等必填信息；修改需携带公告标题(noticeTitle)或公告ID(noticeId)用于定位，可填写公告类型、公告内容、状态、备注；删除按公告标题或公告ID定位。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult batchNoticeCrud(
            @ToolParam(description = "操作类型：add 新增 / update 修改 / delete 删除") String operationType,
            @ToolParam(description = "公告信息列表") List<SysNoticeBo> noticeList,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_CRUD);
            }
            String op = operationType.toLowerCase();
            if (!List.of("add", "update", "delete").contains(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete");
            }
            AjaxResult sizeCheck = checkBatchSize(noticeList, "公告");
            if (sizeCheck != null) {
                return sizeCheck;
            }
            if ("add".equals(op)) {
                for (SysNoticeBo item : noticeList) {
                    AjaxResult validateResult = validate(item);
                    if (validateResult != null) {
                        return validateResult;
                    }
                }
            }
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("operationType", op);
                args.put("noticeList", noticeList.stream().map(this::toMap).toList());
                String detail = "delete".equals(op)
                    ? "：" + joinNames(noticeList.stream().map(this::noticeLabelOf).toList())
                    : "";
                return confirmResult("批量公告管理", op, "确认批量" + opLabel(op) + "公告",
                    "即将批量" + opLabel(op) + " " + noticeList.size() + " 条公告" + detail + "，请确认是否继续。", args);
            }
            BatchResult batch = new BatchResult("成功" + opLabel(op) + "：", "以下公告" + opLabel(op) + "失败：");
            for (SysNoticeBo item : noticeList) {
                String label = noticeLabelOf(item);
                switch (op) {
                    case "add" -> {
                        SysNotice sysNotice = new SysNotice();
                        BeanUtils.copyProperties(item, sysNotice);
                        R<Boolean> result = remoteNoticeService.addNotice(sysNotice);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "update" -> {
                        if (item.getNoticeId() == null && (item.getNoticeTitle() == null || item.getNoticeTitle().isEmpty())) {
                            batch.addFail(label, "缺少公告标题或公告ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchTarget(item, "匹配到多条记录，请携带公告ID");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        SysNotice sysNotice = new SysNotice();
                        BeanUtils.copyProperties(item, sysNotice);
                        sysNotice.setNoticeId(target.getId());
                        R<Boolean> result = remoteNoticeService.updateNotice(sysNotice);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "delete" -> {
                        if (item.getNoticeId() == null && (item.getNoticeTitle() == null || item.getNoticeTitle().isEmpty())) {
                            batch.addFail(label, "缺少公告标题或公告ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchTarget(item,
                            "匹配到多条记录，请使用更精确的公告标题或先查询公告ID");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        R<Boolean> result = remoteNoticeService.deleteNotice(target.getId());
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    default -> batch.addFail(label, "不支持的操作类型：" + op);
                }
            }
            return batch.toResult();
        }, "批量公告管理");
    }

    @Tool(name = "批量岗位管理", description = "批量新增、修改、删除岗位。operationType：add 新增 / update 修改 / delete 删除；postList：岗位列表。新增需填岗位名称、岗位编码等必填信息，可填写排序、状态、备注；修改需携带岗位名称(postName)或岗位ID(postId)用于定位，可填写岗位编码、排序、状态、备注；删除按岗位名称或岗位ID定位。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult batchPostCrud(
            @ToolParam(description = "操作类型：add 新增 / update 修改 / delete 删除") String operationType,
            @ToolParam(description = "岗位信息列表") List<SysPostBo> postList,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_CRUD);
            }
            String op = operationType.toLowerCase();
            if (!List.of("add", "update", "delete").contains(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete");
            }
            AjaxResult sizeCheck = checkBatchSize(postList, "岗位");
            if (sizeCheck != null) {
                return sizeCheck;
            }
            if ("add".equals(op)) {
                for (SysPostBo item : postList) {
                    AjaxResult validateResult = validate(item);
                    if (validateResult != null) {
                        return validateResult;
                    }
                }
            }
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("operationType", op);
                args.put("postList", postList.stream().map(this::toMap).toList());
                String detail = "delete".equals(op)
                    ? "：" + joinNames(postList.stream().map(this::postLabelOf).toList())
                    : "";
                return confirmResult("批量岗位管理", op, "确认批量" + opLabel(op) + "岗位",
                    "即将批量" + opLabel(op) + " " + postList.size() + " 个岗位" + detail + "，请确认是否继续。", args);
            }
            BatchResult batch = new BatchResult("成功" + opLabel(op) + "：", "以下岗位" + opLabel(op) + "失败：");
            for (SysPostBo item : postList) {
                String label = postLabelOf(item);
                switch (op) {
                    case "add" -> {
                        SysPost sysPost = new SysPost();
                        BeanUtils.copyProperties(item, sysPost);
                        R<Boolean> result = remotePostService.addPost(sysPost);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "update" -> {
                        if (item.getPostId() == null && (item.getPostName() == null || item.getPostName().isEmpty())) {
                            batch.addFail(label, "缺少岗位名称或岗位ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchTarget(item, "匹配到多条记录，请携带岗位ID");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        SysPost sysPost = new SysPost();
                        BeanUtils.copyProperties(item, sysPost);
                        sysPost.setPostId(target.getId());
                        R<Boolean> result = remotePostService.updatePost(sysPost);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "delete" -> {
                        if (item.getPostId() == null && (item.getPostName() == null || item.getPostName().isEmpty())) {
                            batch.addFail(label, "缺少岗位名称或岗位ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchTarget(item,
                            "匹配到多条记录，请使用更精确的岗位名称或先查询岗位ID");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        R<Boolean> result = remotePostService.deletePost(target.getId());
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    default -> batch.addFail(label, "不支持的操作类型：" + op);
                }
            }
            return batch.toResult();
        }, "批量岗位管理");
    }

    /**
     * 批量公告场景的目标解析：失败时用 response 承载「不存在/匹配多条」提示，便于逐条汇总
     */
    private TargetResolution resolveBatchTarget(SysNoticeBo item, String multipleMessage) {
        return resolveTargetId(item, item.getNoticeId(), "noticeTitle",
            "缺少公告标题或公告ID", "公告",
            () -> getNoticesByConditions(item), SysNotice::getNoticeId,
            notices -> AjaxResult.error(multipleMessage));
    }

    /**
     * 批量岗位场景的目标解析：失败时用 response 承载「不存在/匹配多条」提示，便于逐条汇总
     */
    private TargetResolution resolveBatchTarget(SysPostBo item, String multipleMessage) {
        return resolveTargetId(item, item.getPostId(), "postName",
            "缺少岗位名称或岗位ID", "岗位",
            () -> getPostsByConditions(item), SysPost::getPostId,
            posts -> AjaxResult.error(multipleMessage));
    }

    private String noticeLabelOf(SysNoticeBo noticeBo) {
        return noticeBo.getNoticeTitle() != null && !noticeBo.getNoticeTitle().isEmpty()
            ? noticeBo.getNoticeTitle() : "ID=" + noticeBo.getNoticeId();
    }

    private String postLabelOf(SysPostBo postBo) {
        return postBo.getPostName() != null && !postBo.getPostName().isEmpty()
            ? postBo.getPostName() : "ID=" + postBo.getPostId();
    }

    private List<SysNoticeBo> toNoticeBoList(List<String> noticeTitles) {
        List<SysNoticeBo> list = new ArrayList<>();
        if (noticeTitles == null) {
            return list;
        }
        for (String noticeTitle : noticeTitles) {
            SysNoticeBo bo = new SysNoticeBo();
            bo.setNoticeTitle(noticeTitle);
            list.add(bo);
        }
        return list;
    }

    private List<SysPostBo> toPostBoList(List<String> postNames) {
        List<SysPostBo> list = new ArrayList<>();
        if (postNames == null) {
            return list;
        }
        for (String postName : postNames) {
            SysPostBo bo = new SysPostBo();
            bo.setPostName(postName);
            list.add(bo);
        }
        return list;
    }

    @Tool(name = "标记公告已读", description = "将公告标记为某用户已读。参数：用户名(userName)，以及公告ID(noticeId)或公告标题(noticeTitle)。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult markNoticeRead(
            @ToolParam(description = "用户名，精确匹配") String userName,
            @ToolParam(required = false, description = "公告ID，优先使用") Long noticeId,
            @ToolParam(required = false, description = "公告标题，模糊匹配") String noticeTitle,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("userName", userName);
        values.put("noticeId", noticeId);
        values.put("noticeTitle", noticeTitle);
        if (userName == null || userName.isEmpty()) {
            return formMissing("用户名不能为空，请补充", values, "userName");
        }
        if (noticeId != null) {
            if (!Boolean.TRUE.equals(confirmed)) {
                return confirmResult("标记公告已读", "update", "确认标记公告已读",
                    "即将为用户「" + userName + "」标记所选公告为已读，请确认是否继续。", values);
            }
            return executeWithErrorHandling(() -> doMarkRead(userName, noticeId), "标记公告已读");
        }
        if (noticeTitle == null || noticeTitle.isEmpty()) {
            return formMissing("必须提供公告ID(noticeId)或公告标题(noticeTitle)，请补充", values, "noticeTitle");
        }
        if (!Boolean.TRUE.equals(confirmed)) {
            return confirmResult("标记公告已读", "update", "确认标记公告已读",
                "即将为用户「" + userName + "」标记公告「" + noticeTitle + "」为已读，请确认是否继续。", values);
        }
        return executeWithErrorHandling(() -> {
            Long userId = resolveUserIdByName(userName);
            if (userId == null) {
                return AjaxResult.error("用户不存在：" + userName);
            }
            SysNotice query = new SysNotice();
            query.setNoticeTitle(noticeTitle);
            R<List<SysNotice>> noticesResult = remoteNoticeService.getNoticeList(query);
            List<SysNotice> notices = noticesResult.getCode() == 200 && noticesResult.getData() != null
                ? noticesResult.getData() : List.of();
            if (notices.isEmpty()) {
                return AjaxResult.error("公告不存在：" + noticeTitle);
            }
            if (notices.size() > 1) {
                return formSelect("查询到 " + notices.size() + " 个公告，请选择要标记已读的公告：",
                    values, notices, SysNotice::getNoticeId, this::noticeLabel, "noticeId", "公告");
            }
            return doMarkRead(userName, notices.getFirst().getNoticeId());
        }, "标记公告已读");
    }

    private AjaxResult doMarkRead(String userName, Long noticeId) {
        Long userId = resolveUserIdByName(userName);
        if (userId == null) {
            return AjaxResult.error("用户不存在：" + userName);
        }
        R<Boolean> result = remoteNoticeService.markRead(noticeId, userId);
        return result.getCode() == 200 && Boolean.TRUE.equals(result.getData())
            ? AjaxResult.success("已为用户「" + userName + "」标记为已读")
            : AjaxResult.error(result.getMsg());
    }

    /** 按用户名精确解析用户ID，找不到返回 null */
    private Long resolveUserIdByName(String userName) {
        SysUser query = new SysUser();
        query.setUserName(userName);
        R<List<SysUser>> result = remoteUserService.getUserList(query);
        if (result.getCode() == 200 && result.getData() != null) {
            return result.getData().stream()
                .filter(u -> userName.equals(u.getUserName()))
                .map(SysUser::getUserId)
                .findFirst()
                .orElse(null);
        }
        return null;
    }
}
