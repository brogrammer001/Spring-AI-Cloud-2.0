package com.mall.chatmcp.sevice.impl;

import com.mall.chatmcp.bo.SysJobBo;
import com.mall.common.core.domain.R;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.system.api.RemoteJobService;
import com.mall.system.api.domain.SysJob;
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
public class JobToolServiceImpl extends BaseToolServiceImpl {

    @Autowired
    private RemoteJobService remoteJobService;

    @Autowired
    public void setValidator(Validator validator) {
        super.setValidator(validator);
    }

    @Tool(name = "定时任务管理", description = "定时任务的新增、修改、删除、状态修改、立即执行。参数包含 operationType(add/update/delete/changeStatus/run)和任务实体。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult jobCrud(SysJobBo jobBo) {
        String operationType = jobBo.getOperationType();
        if (operationType == null || operationType.isEmpty()) {
            return operationForm(jobBo, new String[][]{
                {"add", "新增"}, {"update", "修改"}, {"delete", "删除"},
                {"changestatus", "修改状态"}, {"run", "立即执行"}});
        }
        // 先补齐必填字段（表单），再要求用户确认
        switch (operationType.toLowerCase()) {
            case "add" -> {
                AjaxResult validateResult = validate(jobBo);
                if (validateResult != null) {
                    return validateResult;
                }
            }
            case "update", "delete", "run" -> {
                if (!hasRecordId(jobBo) && (jobBo.getJobName() == null || jobBo.getJobName().isEmpty())) {
                    return formMissing(opLabel(operationType) + "操作必须传入任务名称，请补充", jobBo, "jobName");
                }
            }
            case "changestatus" -> {
                if (!hasRecordId(jobBo) && (jobBo.getJobName() == null || jobBo.getJobName().isEmpty())) {
                    return formMissing("状态修改操作必须传入任务名称，请补充", jobBo, "jobName");
                }
                if (jobBo.getStatus() == null || jobBo.getStatus().isEmpty()) {
                    return formMissing("状态修改操作必须传入任务状态：0正常 1暂停，请补充", jobBo, "status");
                }
            }
            default -> {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete、changeStatus、run");
            }
        }
        if (!isConfirmed(jobBo)) {
            return confirmCrud("定时任务管理", "定时任务", operationType, toMap(jobBo));
        }

        return executeWithErrorHandling(() -> switch (operationType.toLowerCase()) {
            case "add" -> handleJobAdd(jobBo);
            case "update" -> handleJobUpdate(jobBo);
            case "delete" -> handleJobDelete(jobBo);
            case "changestatus" -> handleJobChangeStatus(jobBo);
            case "run" -> handleJobRun(jobBo);
            default -> AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete、changeStatus、run");
        }, "定时任务操作");
    }

    private AjaxResult handleJobAdd(SysJobBo jobBo) {
        SysJob sysJob = new SysJob();
        BeanUtils.copyProperties(jobBo, sysJob);
        if (sysJob.getJobGroup() == null || sysJob.getJobGroup().isEmpty()) {
            sysJob.setJobGroup("DEFAULT");
        }
        if (sysJob.getStatus() == null || sysJob.getStatus().isEmpty()) {
            sysJob.setStatus("0");
        }
        R<Boolean> result = remoteJobService.addJob(sysJob);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("新增成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleJobUpdate(SysJobBo jobBo) {
        TargetResolution target = resolveTargetId(jobBo, jobBo.getJobId(), "jobName",
            "修改操作必须传入任务名称，请补充", "定时任务",
            () -> getJobsByConditions(jobBo), SysJob::getJobId,
            jobs -> disambiguation("查询到 " + jobs.size() + " 个定时任务，请选择要修改的任务：",
                jobBo, jobs, SysJob::getJobName, this::jobLabel, null, "jobName", "任务名称", false,
                List.of(refineField("jobName", "任务名称"), refineField("jobGroup", "任务组名"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        SysJob sysJob = new SysJob();
        BeanUtils.copyProperties(jobBo, sysJob);
        sysJob.setJobId(target.getId());
        R<Boolean> result = remoteJobService.updateJob(sysJob);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("修改成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleJobDelete(SysJobBo jobBo) {
        if ("selectAll".equals(jobBo.getAction())) {
            return batchJobCrud("delete", toJobBoList(jobBo.getSelectedNames()), jobBo.getConfirmed());
        }
        TargetResolution target = resolveTargetId(jobBo, jobBo.getJobId(), "jobName",
            "删除操作必须传入任务名称，请补充", "定时任务",
            () -> getJobsByConditions(jobBo), SysJob::getJobId,
            jobs -> disambiguation("查询到 " + jobs.size() + " 个定时任务，请选择要删除的任务：",
                jobBo, jobs, SysJob::getJobName, this::jobLabel, null, "jobName", "任务名称", true,
                List.of(refineField("jobName", "任务名称"), refineField("jobGroup", "任务组名"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        R<Boolean> result = remoteJobService.deleteJob(target.getId());
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("删除成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleJobChangeStatus(SysJobBo jobBo) {
        if (jobBo.getStatus() == null || jobBo.getStatus().isEmpty()) {
            return formMissing("修改状态操作必须传入任务状态：0正常 1暂停，请补充", jobBo, "status");
        }
        TargetResolution target = resolveTargetId(jobBo, jobBo.getJobId(), "jobName",
            "修改状态操作必须传入任务名称，请补充", "定时任务",
            () -> getJobsByConditions(jobBo), SysJob::getJobId,
            jobs -> disambiguation("查询到 " + jobs.size() + " 个定时任务，请选择要修改状态的任务：",
                jobBo, jobs, SysJob::getJobName, this::jobLabel, null, "jobName", "任务名称", false,
                List.of(refineField("jobName", "任务名称"), refineField("jobGroup", "任务组名"))));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        SysJob sysJob = new SysJob();
        sysJob.setJobId(target.getId());
        sysJob.setStatus(jobBo.getStatus());
        R<Boolean> result = remoteJobService.changeJobStatus(sysJob);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("状态修改成功") : AjaxResult.error(result.getMsg());
    }

    private AjaxResult handleJobRun(SysJobBo jobBo) {
        TargetResolution target = resolveTargetId(jobBo, jobBo.getJobId(), "jobName",
            "立即执行操作必须传入任务名称，请补充", "定时任务",
            () -> getJobsByConditions(jobBo), SysJob::getJobId,
            jobs -> formSelect("查询到 " + jobs.size() + " 个定时任务，请选择要立即执行的任务：",
                jobBo, jobs, SysJob::getJobId, this::jobLabel, "jobId", "定时任务"));
        if (!target.isResolved()) {
            return target.getResponse();
        }
        SysJob sysJob = new SysJob();
        sysJob.setJobId(target.getId());
        R<Boolean> result = remoteJobService.runJob(sysJob);
        return result.getCode() == 200 && result.getData() ? AjaxResult.success("任务已触发执行") : AjaxResult.error(result.getMsg());
    }

    private List<SysJob> getJobsByConditions(SysJobBo jobBo) {
        SysJob query = new SysJob();
        if (jobBo.getJobName() != null && !jobBo.getJobName().isEmpty()) {
            query.setJobName(jobBo.getJobName());
        }
        if (jobBo.getJobGroup() != null && !jobBo.getJobGroup().isEmpty()) {
            query.setJobGroup(jobBo.getJobGroup());
        }
        R<List<SysJob>> result = remoteJobService.getJobList(query);
        if (result.getCode() == 200 && result.getData() != null) {
            return result.getData();
        }
        return List.of();
    }

    private String jobLabel(SysJob j) {
        return "任务名称：" + j.getJobName()
            + "，组名：" + j.getJobGroup()
            + "，Cron：" + j.getCronExpression()
            + "，状态：" + ("0".equals(j.getStatus()) ? "正常" : "暂停");
    }

    private String formatJobList(List<SysJob> jobs) {
        StringBuilder sb = new StringBuilder();
        for (SysJob j : jobs) {
            sb.append("\n- 任务名称：").append(j.getJobName())
              .append("，组名：").append(j.getJobGroup())
              .append("，Cron：").append(j.getCronExpression())
              .append("，状态：").append("0".equals(j.getStatus()) ? "正常" : "暂停");
        }
        return sb.toString();
    }

    @Tool(name = "批量定时任务管理", description = "批量新增、修改、删除定时任务。operationType：add 新增 / update 修改 / delete 删除；jobList：定时任务列表。新增需填任务名称、调用目标、Cron 等必填项，未填组名默认 DEFAULT、状态默认正常；修改需携带任务名称或任务ID用于定位；删除按任务名称或任务ID定位。" + CONFIRMED_MSG + " [JSON]", returnDirect = true)
    public AjaxResult batchJobCrud(
            @ToolParam(description = "操作类型：add 新增 / update 修改 / delete 删除") String operationType,
            @ToolParam(description = "定时任务信息列表") List<SysJobBo> jobList,
            @ToolParam(description = "用户确认标志，用户在前端点击同意按钮后为true，AI不要自行设置该值") Boolean confirmed) {
        return executeWithErrorHandling(() -> {
            if (operationType == null || operationType.isEmpty()) {
                return operationForm(null, OPS_CRUD);
            }
            String op = operationType.toLowerCase();
            if (!List.of("add", "update", "delete").contains(op)) {
                return AjaxResult.error("不支持的操作类型：" + operationType + "，请使用：add、update、delete");
            }
            AjaxResult sizeCheck = checkBatchSize(jobList, "定时任务");
            if (sizeCheck != null) {
                return sizeCheck;
            }
            if ("add".equals(op)) {
                for (SysJobBo jobBo : jobList) {
                    AjaxResult validateResult = validate(jobBo);
                    if (validateResult != null) {
                        return validateResult;
                    }
                }
            }
            if (!Boolean.TRUE.equals(confirmed)) {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("operationType", op);
                args.put("jobList", jobList.stream().map(this::toMap).toList());
                String detail = "delete".equals(op)
                    ? "：" + joinNames(jobList.stream().map(this::jobLabelOf).toList())
                    : "";
                return confirmResult("批量定时任务管理", op, "确认批量" + opLabel(op) + "定时任务",
                    "即将批量" + opLabel(op) + " " + jobList.size() + " 个定时任务" + detail + "，请确认是否继续。", args);
            }
            BatchResult batch = new BatchResult("成功" + opLabel(op) + "：", "以下定时任务" + opLabel(op) + "失败：");
            for (SysJobBo item : jobList) {
                String label = jobLabelOf(item);
                switch (op) {
                    case "add" -> {
                        SysJob sysJob = new SysJob();
                        BeanUtils.copyProperties(item, sysJob);
                        if (sysJob.getJobGroup() == null || sysJob.getJobGroup().isEmpty()) {
                            sysJob.setJobGroup("DEFAULT");
                        }
                        if (sysJob.getStatus() == null || sysJob.getStatus().isEmpty()) {
                            sysJob.setStatus("0");
                        }
                        R<Boolean> result = remoteJobService.addJob(sysJob);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "update" -> {
                        if (item.getJobId() == null && (item.getJobName() == null || item.getJobName().isEmpty())) {
                            batch.addFail(label, "缺少任务名称或任务ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchTarget(item,
                            "匹配到多条记录，请携带任务ID");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        SysJob sysJob = new SysJob();
                        BeanUtils.copyProperties(item, sysJob);
                        sysJob.setJobId(target.getId());
                        R<Boolean> result = remoteJobService.updateJob(sysJob);
                        if (result.getCode() == 200 && result.getData()) {
                            batch.addSuccess(label);
                        } else {
                            batch.addFail(label, result.getMsg());
                        }
                    }
                    case "delete" -> {
                        if (item.getJobId() == null && (item.getJobName() == null || item.getJobName().isEmpty())) {
                            batch.addFail(label, "缺少任务名称或任务ID");
                            continue;
                        }
                        TargetResolution target = resolveBatchTarget(item,
                            "匹配到多条记录，请使用更精确的任务名称或携带任务组名");
                        if (!target.isResolved()) {
                            batch.addFail(label, target.getResponseMessage());
                            continue;
                        }
                        R<Boolean> result = remoteJobService.deleteJob(target.getId());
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
        }, "批量定时任务管理");
    }

    /**
     * 批量场景的目标解析：失败时用 response 承载「不存在/匹配多条」提示，便于逐条汇总
     */
    private TargetResolution resolveBatchTarget(SysJobBo item, String multipleMessage) {
        return resolveTargetId(item, item.getJobId(), "jobName",
            "缺少任务名称或任务ID", "定时任务",
            () -> getJobsByConditions(item), SysJob::getJobId,
            jobs -> AjaxResult.error(multipleMessage));
    }

    private String jobLabelOf(SysJobBo jobBo) {
        return jobBo.getJobName() != null && !jobBo.getJobName().isEmpty()
            ? jobBo.getJobName() : "ID=" + jobBo.getJobId();
    }

    private List<SysJobBo> toJobBoList(List<String> jobNames) {
        List<SysJobBo> list = new ArrayList<>();
        if (jobNames == null) {
            return list;
        }
        for (String jobName : jobNames) {
            SysJobBo bo = new SysJobBo();
            bo.setJobName(jobName);
            list.add(bo);
        }
        return list;
    }
}
