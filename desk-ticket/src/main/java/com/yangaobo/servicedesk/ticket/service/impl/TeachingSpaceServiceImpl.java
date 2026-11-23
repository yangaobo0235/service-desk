package com.yangaobo.servicedesk.ticket.service.impl;

import com.yangaobo.servicedesk.common.base.CommonErrorCode;
import com.yangaobo.servicedesk.common.exception.BusinessException;
import com.yangaobo.servicedesk.common.util.IdentifierGenerator;
import com.yangaobo.servicedesk.ticket.model.form.support.TeachingSpaceForm;
import com.yangaobo.servicedesk.ticket.model.form.support.ServiceStatusForm;
import com.yangaobo.servicedesk.ticket.component.RequestDigest;
import com.yangaobo.servicedesk.ticket.component.BusinessTransaction;
import com.yangaobo.servicedesk.ticket.service.ICatalogEventService;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import java.util.function.Supplier;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yangaobo.servicedesk.api.user.dto.IdentityDTO;
import com.yangaobo.servicedesk.common.base.PageVO;
import com.yangaobo.servicedesk.ticket.mapper.TeachingSpaceMapper;
import com.yangaobo.servicedesk.ticket.model.entity.TeachingSpaceEntity;
import com.yangaobo.servicedesk.ticket.model.form.support.SupportQueryForm;
import com.yangaobo.servicedesk.ticket.model.vo.support.TeachingSpaceVO;
import com.yangaobo.servicedesk.ticket.service.ITeachingSpaceService;
import com.yangaobo.servicedesk.ticket.service.SupportAuthorization;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 按当前操作者的学校范围展示启用场所。
 * @author yangaobo
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name="desk.ticket.enabled",havingValue="true",matchIfMissing=true)
public class TeachingSpaceServiceImpl extends ServiceImpl<TeachingSpaceMapper,TeachingSpaceEntity> implements ITeachingSpaceService {
    private final ICatalogEventService events;
    private final BusinessTransaction transactions;
    private final RequestDigest digest;

    /** {@inheritDoc} */
    @Override
    public PageVO<TeachingSpaceVO> available(IdentityDTO actor, SupportQueryForm form) {
        return list(actor, form, false);
    }

    /** {@inheritDoc} */
    @Override
    public PageVO<TeachingSpaceVO> list(IdentityDTO actor, SupportQueryForm form, boolean management) {
        String school = SupportAuthorization.customer(actor, form.getCustomerId());
        if (management) SupportAuthorization.agent(actor, school);
        String status = management ? form.getStatus() : "ACTIVE";
        var query = new LambdaQueryWrapper<TeachingSpaceEntity>().eq(TeachingSpaceEntity::getSchoolId,school)
                .eq(status != null, TeachingSpaceEntity::getStatus, status).orderByAsc(TeachingSpaceEntity::getRoomCode);
        var page = baseMapper.selectPage(new Page<>(form.getPageNum(),form.getPageSize()), query);
        return PageVO.of(page.getRecords().stream().map(TeachingSpaceVO::of).toList(), page.getTotal(), form);
    }
    /** {@inheritDoc} */
    @Override
    public TeachingSpaceVO query(IdentityDTO actor, String id, boolean management) {
        var room = baseMapper.selectById(id);
        if (room == null) throw new BusinessException(CommonErrorCode.NOT_FOUND);
        if (management) SupportAuthorization.agent(actor, room.getSchoolId());
        else {
            SupportAuthorization.customer(actor, room.getSchoolId());
            if (!"ACTIVE".equals(room.getStatus())) throw new BusinessException(CommonErrorCode.NOT_FOUND);
        }
        return TeachingSpaceVO.of(room);
    }

    /** {@inheritDoc} */
    @Override
    public TeachingSpaceVO saveSpace(IdentityDTO actor, TeachingSpaceForm form, boolean create) {
        SupportAuthorization.agent(actor, form.getSchoolId());
        if (create ? form.getId() != null || form.getRowVersion() != null
                : form.getId() == null || form.getRowVersion() == null)
            throw new BusinessException(CommonErrorCode.INVALID_REQUEST);
        String type = create ? "ROOM_CREATED" : "ROOM_UPDATED";
        String hash = digest.hash(type, form.getId(), form);
        return change(actor, form.getClientActionId(), hash, () -> {
            var room = create ? new TeachingSpaceEntity() : baseMapper.lock(form.getSchoolId(), form.getId());
            if (room == null) throw new BusinessException(CommonErrorCode.NOT_FOUND);
            var before = create ? null : TeachingSpaceVO.of(room);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            if (create) {
                room.setId(IdentifierGenerator.next());
                room.setSchoolId(form.getSchoolId());
                room.setRoomCode(form.getRoomCode().strip());
                room.setCreatedAt(now);
                room.setCreatedBy(actor.getOwnerId());
                room.setRowVersion(0L);
                room.setStatus("ACTIVE");
            } else {
                if (!Objects.equals(room.getRowVersion(), form.getRowVersion())
                        || !room.getRoomCode().equals(form.getRoomCode().strip()) || !"ACTIVE".equals(room.getStatus()))
                    throw new BusinessException(CommonErrorCode.CONFLICT);
                room.setRowVersion(room.getRowVersion() + 1);
            }
            room.setRoomKind(form.getRoomKind());
            room.setCampusName(form.getCampusName().strip());
            room.setBuildingName(form.getBuildingName().strip());
            room.setRoomLabel(form.getRoomLabel().strip());
            room.setServiceAreaCode(form.getServiceAreaCode());
            room.setUpdatedAt(now);
            room.setUpdatedBy(actor.getOwnerId());
            if (create) baseMapper.insert(room);
            else baseMapper.updateById(room);
            var result = TeachingSpaceVO.of(room);
            events.append(actor, room.getId(), form.getClientActionId(), hash, type, before, result, form.getReason());
            return result;
        });
    }

    /** {@inheritDoc} */
    @Override
    public TeachingSpaceVO retire(IdentityDTO actor, ServiceStatusForm form) {
        var visible = query(actor, form.getId(), true);
        String hash = digest.hash("ROOM_RETIRED", form.getId(), form);
        return change(actor, form.getClientActionId(), hash, () -> {
            var room = baseMapper.lock(visible.getSchoolId(), form.getId());
            if (!room.getRowVersion().equals(form.getRowVersion()) || !"ACTIVE".equals(room.getStatus()))
                throw new BusinessException(CommonErrorCode.CONFLICT);
            var before = TeachingSpaceVO.of(room);
            room.setStatus("RETIRED");
            room.setRowVersion(room.getRowVersion() + 1);
            room.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
            room.setUpdatedBy(actor.getOwnerId());
            baseMapper.updateById(room);
            var result = TeachingSpaceVO.of(room);
            events.append(actor, room.getId(), form.getClientActionId(), hash, "ROOM_RETIRED", before, result, form.getReason());
            return result;
        });
    }

    /** 在原键回执核验与本地写事务间处理并发重放。 */
    private TeachingSpaceVO change(IdentityDTO actor, String key, String hash, Supplier<TeachingSpaceVO> write) {
        Supplier<TeachingSpaceVO> replay = () -> {
            var event = events.receipt(actor, key, hash);
            return event == null ? null : query(actor, event.getRoomId(), true);
        };
        return transactions.execute(() -> {
            var existing = replay.get();
            return existing == null ? write.get() : existing;
        }, replay);
    }
}
