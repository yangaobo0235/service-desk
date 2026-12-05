package com.yangaobo.servicedesk.ticket.controller.app;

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
@RequestMapping("/api/v1/tickets/teaching-spaces")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "desk.ticket.enabled", havingValue = "true", matchIfMissing = true)
public class TeachingSpaceController {
    private final ITeachingSpaceService spaces;
    private final CurrentActor currentActor;

    /**
     * 分页查找本人学校的场所。
     */
    @GetMapping
    public Result<PageVO<TeachingSpaceVO>> list(@Valid SupportQueryForm form) {
        return Result.success(spaces.available(currentActor.requireIdentity(), form));
    }

    /**
     * 根据二维码标识核对当前场所。
     */
    @GetMapping("/{id}")
    public Result<TeachingSpaceVO> query(@PathVariable String id) {
        return Result.success(spaces.query(currentActor.requireIdentity(), id, false));
    }
}
