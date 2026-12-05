package com.yangaobo.servicedesk.ticket.service;

import com.yangaobo.servicedesk.ticket.model.form.support.TeachingSpaceForm;
import com.yangaobo.servicedesk.ticket.model.form.support.ServiceStatusForm;
import com.baomidou.mybatisplus.spring.service.IService;
import com.yangaobo.servicedesk.ticket.model.entity.TeachingSpaceEntity;
import com.yangaobo.servicedesk.api.user.dto.IdentityDTO;
import com.yangaobo.servicedesk.common.base.PageVO;
import com.yangaobo.servicedesk.ticket.model.form.support.SupportQueryForm;
import com.yangaobo.servicedesk.ticket.model.vo.support.TeachingSpaceVO;

/**
 * 在学校范围内查找可报修场所。
 *
 * @author yangaobo
 */
public interface ITeachingSpaceService extends IService<TeachingSpaceEntity> {
    /**
     * 分页列出师生有权使用的场所。
     */
    PageVO<TeachingSpaceVO> available(IdentityDTO actor, SupportQueryForm form);

    /**
     * 按学校和当前角色分页读取管理或师生视图。
     */
    PageVO<TeachingSpaceVO> list(IdentityDTO actor, SupportQueryForm form, boolean management);

    /**
     * 读取当前可见的教室或机房。
     */
    TeachingSpaceVO query(IdentityDTO actor, String id, boolean management);

    /**
     * 在值班人员学校范围内维护场所。
     */
    TeachingSpaceVO saveSpace(IdentityDTO actor, TeachingSpaceForm form, boolean create);

    /**
     * 停用场所，保留历史工单和资产位置。
     */
    TeachingSpaceVO retire(IdentityDTO actor, ServiceStatusForm form);
}
