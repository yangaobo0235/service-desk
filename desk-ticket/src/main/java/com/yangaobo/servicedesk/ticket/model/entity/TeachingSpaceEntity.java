package com.yangaobo.servicedesk.ticket.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 公共教室或机房的场所记录。
 *
 * @author yangaobo
 */
@Data
@TableName("it_teaching_space")
public class TeachingSpaceEntity {
    /**
     * 场所标识。
     */
    @com.baomidou.mybatisplus.annotation.TableId(type = com.baomidou.mybatisplus.annotation.IdType.INPUT)
    private String id;
    /**
     * 学校标识。
     */
    private String schoolId;
    /**
     * 校内场所代码。
     */
    private String roomCode;
    /**
     * 场所类型。
     */
    private String roomKind;
    /**
     * 校区。
     */
    private String campusName;
    /**
     * 楼栋。
     */
    private String buildingName;
    /**
     * 房间名称。
     */
    private String roomLabel;
    /**
     * 出勤区域。
     */
    private String serviceAreaCode;
    /**
     * 当前状态。
     */
    private String status;
    /**
     * 登记人。
     */
    private String createdBy;
    /**
     * 最后维护人。
     */
    private String updatedBy;
    /**
     * 登记时间。
     */
    private LocalDateTime createdAt;
    /**
     * 维护时间。
     */
    private LocalDateTime updatedAt;
    /**
     * 写版本。
     */
    private Long rowVersion;
}
