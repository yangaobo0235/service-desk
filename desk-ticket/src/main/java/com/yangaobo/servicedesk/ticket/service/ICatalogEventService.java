package com.yangaobo.servicedesk.ticket.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.yangaobo.servicedesk.api.user.dto.IdentityDTO;
import com.yangaobo.servicedesk.common.base.PageVO;
import com.yangaobo.servicedesk.ticket.model.entity.CatalogEventEntity;
import com.yangaobo.servicedesk.ticket.model.form.support.ServiceEventsForm;
import com.yangaobo.servicedesk.ticket.model.vo.support.ServiceEventVO;

/**
 * 教学目录变更审计的业务边界。
 *
 * @author yangaobo
 */
public interface ICatalogEventService extends IService<CatalogEventEntity> {
    /**
     * 在当前权限内读取同一操作者动作键，异义冲突。
     */
    CatalogEventEntity receipt(IdentityDTO actor, String key, String hash);

    /**
     * 与项目或资格变更同事务追加不可变事件。
     */
    void append(
            IdentityDTO actor,
            String service,
            String key,
            String hash,
            String type,
            Object before,
            Object after,
            String reason);

    /**
     * 按有权目标分页读取变更历史。
     */
    PageVO<ServiceEventVO> events(IdentityDTO actor, ServiceEventsForm form);

    /**
     * 读取值班人员授权的场所或设备历史。
     */
    PageVO<ServiceEventVO> resourceEvents(IdentityDTO actor, ServiceEventsForm form, boolean room);
}
