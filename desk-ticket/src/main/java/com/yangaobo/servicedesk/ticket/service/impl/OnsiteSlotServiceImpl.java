package com.yangaobo.servicedesk.ticket.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.yangaobo.servicedesk.api.user.dto.IdentityDTO;
import com.yangaobo.servicedesk.common.base.BasePageForm;
import com.yangaobo.servicedesk.common.base.CommonErrorCode;
import com.yangaobo.servicedesk.common.base.IdVersionForm;
import com.yangaobo.servicedesk.common.base.PageVO;
import com.yangaobo.servicedesk.common.exception.BusinessException;
import com.yangaobo.servicedesk.common.util.IdentifierGenerator;
import com.yangaobo.servicedesk.ticket.component.BusinessTransaction;
import com.yangaobo.servicedesk.ticket.mapper.OnsiteSlotMapper;
import com.yangaobo.servicedesk.ticket.mapper.TicketMapper;
import com.yangaobo.servicedesk.ticket.model.entity.OnsiteSlotEntity;
import com.yangaobo.servicedesk.ticket.model.enums.OnsiteSlotStatusEnum;
import com.yangaobo.servicedesk.ticket.model.form.onsite.OnsiteSlotForm;
import com.yangaobo.servicedesk.ticket.model.form.onsite.OnsiteSlotUpdateForm;
import com.yangaobo.servicedesk.ticket.model.vo.onsite.OnsiteSlotVO;
import com.yangaobo.servicedesk.ticket.service.IOnsiteSlotService;
import com.yangaobo.servicedesk.ticket.service.OnsiteViews;
import com.yangaobo.servicedesk.ticket.service.SupportAuthorization;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZoneId;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 管理固定时段；容量变更只由预约事务维护。
 *
 * @author yangaobo
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "desk.ticket.enabled", havingValue = "true", matchIfMissing = true)
public class OnsiteSlotServiceImpl extends ServiceImpl<OnsiteSlotMapper, OnsiteSlotEntity>
        implements IOnsiteSlotService {
    private static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Shanghai");
    private final BusinessTransaction transactions;
    private final TicketMapper ticketMapper;

    /**
     * {@inheritDoc}
     */
    @Override
    public OnsiteSlotVO query(IdentityDTO actor, String id) {
        SupportAuthorization.administrator(actor);
        var slot = baseMapper.selectById(id);
        if (slot == null) throw new BusinessException(CommonErrorCode.NOT_FOUND);
        return OnsiteViews.slot(slot);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public OnsiteSlotVO update(IdentityDTO actor, OnsiteSlotUpdateForm form) {
        SupportAuthorization.administrator(actor);
        return transactions.execute(
                () -> {
                    var slot = baseMapper.lock(form.getId());
                    if (slot == null) throw new BusinessException(CommonErrorCode.NOT_FOUND);
                    if (!slot.getRowVersion().equals(form.getRowVersion())
                            || !OnsiteSlotStatusEnum.DRAFT.getValue().equals(slot.getStatus()))
                        throw new BusinessException(CommonErrorCode.CONFLICT);
                    LocalDateTime now = ticketMapper.decisionTime();
                    applyWindow(slot, form, now);
                    slot.setRowVersion(slot.getRowVersion() + 1);
                    slot.setUpdatedAt(now);
                    baseMapper.updateById(slot);
                    return OnsiteViews.slot(slot);
                },
                () -> null);
    }

    /**
     * 按校园本地日期校验人工排班，比较和存储统一使用 UTC。
     */
    private void applyWindow(OnsiteSlotEntity slot, OnsiteSlotForm form, LocalDateTime now) {
        var starts = form.getStartsAt().withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        var ends = form.getEndsAt().withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        var opens = form.getBookingOpensAt().withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        var closes = form.getBookingClosesAt().withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        if (!now.isBefore(opens) || !opens.isBefore(closes) || closes.isAfter(starts)
                || !starts.isBefore(ends) || !campusDay(starts).equals(campusDay(ends))
                || starts.getNano() % 1000 != 0 || ends.getNano() % 1000 != 0
                || opens.getNano() % 1000 != 0 || closes.getNano() % 1000 != 0)
            throw new BusinessException(CommonErrorCode.INVALID_REQUEST);
        slot.setSchoolId(form.getSchoolId());
        slot.setServiceAreaCode(form.getServiceAreaCode());
        slot.setStartsAt(starts);
        slot.setEndsAt(ends);
        slot.setBookingOpensAt(opens);
        slot.setBookingClosesAt(closes);
        slot.setCapacity(form.getCapacity());
    }

    /**
     * 获取 UTC 预约时刻在学校所在地的日期。
     */
    private java.time.LocalDate campusDay(LocalDateTime utc) {
        return utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(CAMPUS_ZONE).toLocalDate();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public PageVO<OnsiteSlotVO> list(IdentityDTO actor, BasePageForm form) {
        SupportAuthorization.administrator(actor);
        long total = baseMapper.countSlots();
        var records = baseMapper.listSlots(form.getPageSize(), form.offset()).stream().map(OnsiteViews::slot).toList();
        return PageVO.of(records, total, form);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public OnsiteSlotVO add(IdentityDTO actor, OnsiteSlotForm form) {
        SupportAuthorization.administrator(actor);
        return transactions.execute(
                () -> {
                    LocalDateTime now = ticketMapper.decisionTime();
                    OnsiteSlotEntity slot = new OnsiteSlotEntity();
                    slot.setId(IdentifierGenerator.next());
                    applyWindow(slot, form, now);
                    slot.setReservedCount(0);
                    slot.setStatus(OnsiteSlotStatusEnum.DRAFT.getValue());
                    slot.setCreatedBy(actor.getOwnerId());
                    slot.setCreatedAt(now);
                    slot.setUpdatedAt(now);
                    slot.setRowVersion(0L);
                    baseMapper.insert(slot);
                    return OnsiteViews.slot(slot);
                },
                () -> null);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public OnsiteSlotVO change(IdentityDTO actor, IdVersionForm form, boolean close) {
        SupportAuthorization.administrator(actor);
        return transactions.executeRangeLocked(
                () -> {
                    OnsiteSlotEntity slot = close ? baseMapper.lock(form.getId()) : lockForPublish(form);
                    if (slot == null) throw new BusinessException(CommonErrorCode.NOT_FOUND);
                    if (!slot.getRowVersion().equals(form.getRowVersion())
                            || !(close
                            ? OnsiteSlotStatusEnum.PUBLISHED.getValue()
                            : OnsiteSlotStatusEnum.DRAFT.getValue())
                            .equals(slot.getStatus()))
                        throw new BusinessException(CommonErrorCode.CONFLICT);
                    LocalDateTime now = ticketMapper.decisionTime();
                    if (!close && now.isAfter(slot.getBookingOpensAt()))
                        throw new BusinessException(CommonErrorCode.CONFLICT);
                    if (close) {
                        slot.setStatus(OnsiteSlotStatusEnum.CLOSED.getValue());
                        slot.setClosedAt(now);
                        slot.setClosedBy(actor.getOwnerId());
                    } else {
                        slot.setStatus(OnsiteSlotStatusEnum.PUBLISHED.getValue());
                        slot.setPublishedAt(now);
                        slot.setPublishedBy(actor.getOwnerId());
                    }
                    slot.setRowVersion(slot.getRowVersion() + 1);
                    slot.setUpdatedAt(now);
                    baseMapper.updateById(slot);
                    return OnsiteViews.slot(slot);
                });
    }

    /**
     * 先读出候选区间，再在有序锁定读中核验当前草稿和有效容量窗口。
     */
    private OnsiteSlotEntity lockForPublish(IdVersionForm form) {
        var candidate = baseMapper.selectById(form.getId());
        if (candidate == null) throw new BusinessException(CommonErrorCode.NOT_FOUND);
        var day = campusDay(candidate.getStartsAt());
        var start = day.atStartOfDay(CAMPUS_ZONE).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        var end = day.plusDays(1).atStartOfDay(CAMPUS_ZONE).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        var slots = baseMapper.lockDay(candidate.getSchoolId(), candidate.getServiceAreaCode(), start, end);
        var current = slots.stream().filter(row -> row.getId().equals(form.getId())).findFirst()
                .orElseThrow(() -> new BusinessException(CommonErrorCode.CONFLICT));
        for (var row : slots) {
            boolean occupied = "PUBLISHED".equals(row.getStatus())
                    || ("CLOSED".equals(row.getStatus()) && row.getReservedCount() > 0);
            if (!row.getId().equals(current.getId()) && occupied
                    && row.getStartsAt().isBefore(current.getEndsAt())
                    && current.getStartsAt().isBefore(row.getEndsAt()))
                throw new BusinessException(CommonErrorCode.CONFLICT);
        }
        return current;
    }
}
