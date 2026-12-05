package com.yangaobo.servicedesk.ticket.controller.admin;

import com.yangaobo.servicedesk.ticket.service.ICatalogEventService;
import com.yangaobo.servicedesk.ticket.model.form.support.ServiceEventsForm;
import com.yangaobo.servicedesk.ticket.model.vo.support.ServiceEventVO;
import com.yangaobo.servicedesk.common.base.IdForm;
import com.yangaobo.servicedesk.ticket.model.form.support.TeachingSpaceForm;
import com.yangaobo.servicedesk.ticket.model.form.support.ServiceStatusForm;
import com.yangaobo.servicedesk.common.base.PageVO;
import com.yangaobo.servicedesk.common.base.Result;
import com.yangaobo.servicedesk.ticket.security.CurrentActor;
import com.yangaobo.servicedesk.ticket.model.form.support.SupportQueryForm;
import com.yangaobo.servicedesk.ticket.model.vo.support.TeachingSpaceVO;
import com.yangaobo.servicedesk.ticket.service.ITeachingSpaceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

/**
 * 师生报修时的教学场所入口。
 *
 * @author yangaobo
 */
@RestController
@RequestMapping("/api/v1/admin/teaching-space")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "desk.ticket.enabled", havingValue = "true", matchIfMissing = true)
public class TeachingSpaceAdminController {
    private final ITeachingSpaceService spaces;
    private final CurrentActor currentActor;

    /**
     * 值班人员在本人学校范围内查找场所。
     */
    @PostMapping("/list")
    public Result<PageVO<TeachingSpaceVO>> list(@Valid @RequestBody SupportQueryForm form) {
        return Result.success(spaces.list(currentActor.requireIdentity(), form, true));
    }

    /**
     * 值班人员在本人学校范围内读取详情。
     */
    @PostMapping("/query")
    public Result<TeachingSpaceVO> query(@Valid @RequestBody IdForm form) {
        return Result.success(spaces.query(currentActor.requireIdentity(), form.getId(), true));
    }

    /**
     * 值班人员在本人学校范围内登记场所。
     */
    @PostMapping("/add")
    public Result<TeachingSpaceVO> add(@Valid @RequestBody TeachingSpaceForm form) {
        return Result.success(spaces.saveSpace(currentActor.requireIdentity(), form, true));
    }

    /**
     * 值班人员在本人学校范围内更新场所。
     */
    @PostMapping("/update")
    public Result<TeachingSpaceVO> update(@Valid @RequestBody TeachingSpaceForm form) {
        return Result.success(spaces.saveSpace(currentActor.requireIdentity(), form, false));
    }

    /**
     * 值班人员在本人学校范围内停用场所。
     */
    @PostMapping("/retire")
    public Result<TeachingSpaceVO> retire(@Valid @RequestBody ServiceStatusForm form) {
        return Result.success(spaces.retire(currentActor.requireIdentity(), form));
    }

    private final ICatalogEventService audit;

    /**
     * 读取所选资源在当前授权范围内的维护历史。
     */
    @PostMapping("/events")
    public Result<PageVO<ServiceEventVO>> events(@Valid @RequestBody ServiceEventsForm form) {
        return Result.success(audit.resourceEvents(currentActor.requireIdentity(), form, true));
    }
}
