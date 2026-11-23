package com.yangaobo.servicedesk.ticket.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yangaobo.servicedesk.ticket.model.entity.TeachingSpaceEntity;
import org.apache.ibatis.annotations.Param;

/**
 * 教学场所读写映射。
 * @author yangaobo
 */
public interface TeachingSpaceMapper extends BaseMapper<TeachingSpaceEntity> {
    /** 受理时锁定指定学校的场所。 */
    TeachingSpaceEntity lock(@Param("school") String school, @Param("id") String id);
}
