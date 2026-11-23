package com.yangaobo.servicedesk.ticket.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.yangaobo.servicedesk.ticket.mapper.TeachingSpaceMapper;
import com.yangaobo.servicedesk.ticket.mapper.DeviceMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yangaobo.servicedesk.api.user.dto.IdentityDTO;
import com.yangaobo.servicedesk.common.base.CommonErrorCode;
import com.yangaobo.servicedesk.common.base.PageVO;
import com.yangaobo.servicedesk.common.exception.BusinessException;
import com.yangaobo.servicedesk.common.util.IdentifierGenerator;
import com.yangaobo.servicedesk.ticket.mapper.CatalogEventMapper;
import com.yangaobo.servicedesk.ticket.model.entity.CatalogEventEntity;
import com.yangaobo.servicedesk.ticket.model.form.support.ServiceEventsForm;
import com.yangaobo.servicedesk.ticket.model.vo.support.ServiceEventVO;
import com.yangaobo.servicedesk.ticket.service.ICatalogEventService;
import com.yangaobo.servicedesk.ticket.service.SupportAuthorization;
import com.yangaobo.servicedesk.ticket.service.TicketViews;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 教学目录变更审计的业务边界。
 *
 * @author yangaobo
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "desk.ticket.enabled", havingValue = "true", matchIfMissing = true)
public class CatalogEventServiceImpl extends ServiceImpl<CatalogEventMapper, CatalogEventEntity> implements ICatalogEventService {
    private final TeachingSpaceMapper spaces;
    private final DeviceMapper devices;
    private final ObjectMapper objectMapper;

    /**
     * {@inheritDoc}
     */
    @Override
    public CatalogEventEntity receipt(IdentityDTO actor, String key, String hash) {
        CatalogEventEntity event =
                baseMapper.selectOne(
                        new LambdaQueryWrapper<CatalogEventEntity>()
                                .eq(CatalogEventEntity::getActorId, actor.getOwnerId())
                                .eq(CatalogEventEntity::getClientActionId, key));
        if (event == null) return null;
        if (event.getRoomId() != null) {
            var room = spaces.selectById(event.getRoomId());
            if (room == null) throw new BusinessException(CommonErrorCode.NOT_FOUND);
            SupportAuthorization.agent(actor, room.getSchoolId());
        } else if (event.getDeviceId() != null) {
            var device = devices.selectById(event.getDeviceId());
            if (device == null) throw new BusinessException(CommonErrorCode.NOT_FOUND);
            SupportAuthorization.agent(actor, device.getCustomerId());
        } else {
            SupportAuthorization.administrator(actor);
        }
        if (!event.getRequestHash().equals(hash))
            throw new BusinessException(CommonErrorCode.CONFLICT);
        return event;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(
            IdentityDTO actor,
            String service,
            String key,
            String hash,
            String type,
            Object before,
            Object after,
            String reason) {
        CatalogEventEntity event = new CatalogEventEntity();
        event.setId(IdentifierGenerator.next());
        if (type.startsWith("ROOM_")) event.setRoomId(service);
        else if (type.startsWith("DEVICE_")) event.setDeviceId(service);
        else event.setServiceItemId(service);
        event.setActorId(actor.getOwnerId());
        event.setClientActionId(key);
        event.setRequestHash(hash);
        event.setEventType(type);
        ObjectNode details = objectMapper.createObjectNode();
        details.put("schema_version", 1);
        details.put("reason", reason);
        details.set("before", objectMapper.valueToTree(before));
        details.set("after", objectMapper.valueToTree(after));
        event.setDetails(details);
        event.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        baseMapper.insert(event);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public PageVO<ServiceEventVO> events(
            IdentityDTO actor, ServiceEventsForm form) {
        SupportAuthorization.administrator(actor);
        long total = baseMapper.countEvents(form.getId());
        var records = baseMapper.listEvents(form.getId(), form.getPageSize(), form.offset())
                .stream().map(TicketViews::of).toList();
        return PageVO.of(records, total, form);
    }

    /** {@inheritDoc} */
    @Override
    public PageVO<ServiceEventVO> resourceEvents(IdentityDTO actor, ServiceEventsForm form, boolean room) {
        var query = new LambdaQueryWrapper<CatalogEventEntity>();
        if (room) {
            var target = spaces.selectById(form.getId());
            if (target == null) throw new BusinessException(CommonErrorCode.NOT_FOUND);
            SupportAuthorization.agent(actor, target.getSchoolId());
            query.eq(CatalogEventEntity::getRoomId, target.getId());
        } else {
            var target = devices.selectById(form.getId());
            if (target == null) throw new BusinessException(CommonErrorCode.NOT_FOUND);
            SupportAuthorization.agent(actor, target.getCustomerId());
            query.eq(CatalogEventEntity::getDeviceId, target.getId());
        }
        query.orderByAsc(CatalogEventEntity::getCreatedAt, CatalogEventEntity::getId);
        var page = baseMapper.selectPage(new Page<>(form.getPageNum(), form.getPageSize()), query);
        return PageVO.of(page.getRecords().stream().map(TicketViews::of).toList(),page.getTotal(),form);
    }
}
