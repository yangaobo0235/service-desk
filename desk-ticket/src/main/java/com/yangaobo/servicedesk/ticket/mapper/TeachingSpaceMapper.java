package com.yangaobo.servicedesk.ticket.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yangaobo.servicedesk.ticket.model.entity.TeachingSpaceEntity;

import java.util.List;

import org.apache.ibatis.annotations.Param;

/**
 * 教学场所读写映射。
 *
 * @author yangaobo
 */
public interface TeachingSpaceMapper extends BaseMapper<TeachingSpaceEntity> {
    /**
     * 受理时锁定指定学校的场所。
     */
    TeachingSpaceEntity lock(@Param("school") String school, @Param("id") String id);

    /**
     * 按学校和可选状态统计场所。
     */
    long countSpaces(@Param("school") String school, @Param("status") String status);

    /**
     * 按场所编号稳定分页，使用与总数相同的授权范围。
     */
    List<TeachingSpaceEntity> listSpaces(@Param("school") String school, @Param("status") String status,
                                         @Param("limit") int limit, @Param("offset") long offset);
}
