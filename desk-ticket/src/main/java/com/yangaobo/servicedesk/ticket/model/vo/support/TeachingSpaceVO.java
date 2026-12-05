package com.yangaobo.servicedesk.ticket.model.vo.support;

import lombok.Data;
import com.yangaobo.servicedesk.ticket.model.entity.TeachingSpaceEntity;

/**
 * 师生查找教室所需的公开定位信息。
 *
 * @author yangaobo
 */
@Data
public class TeachingSpaceVO {
    /**
     * 场所标识。
     */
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
     * 从场所记录构建公开投影。
     */
    public static TeachingSpaceVO of(TeachingSpaceEntity room) {
        TeachingSpaceVO result = new TeachingSpaceVO();
        result.id = room.getId();
        result.schoolId = room.getSchoolId();
        result.roomCode = room.getRoomCode();
        result.roomKind = room.getRoomKind();
        result.campusName = room.getCampusName();
        result.buildingName = room.getBuildingName();
        result.roomLabel = room.getRoomLabel();
        result.serviceAreaCode = room.getServiceAreaCode();
        result.status = room.getStatus();
        result.rowVersion = room.getRowVersion();
        return result;
    }

    /**
     * 场所状态。
     */
    private String status;
    /**
     * 写版本。
     */
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = com.yangaobo.servicedesk.common.serialize.DecimalStringSerializer.class)
    private Long rowVersion;
}
