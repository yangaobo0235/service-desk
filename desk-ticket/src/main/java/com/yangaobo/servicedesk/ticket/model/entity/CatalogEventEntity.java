package com.yangaobo.servicedesk.ticket.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 项目与资格变更审计的持久化映射。
 *
 * @author yangaobo
 */
@Data
@NoArgsConstructor
@TableName(value = "it_catalog_event", autoResultMap = true)
public class CatalogEventEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键。
     */
    @TableId(value = "id", type = IdType.INPUT)
    private String id;

    /**
     * 本地FK→it_service_item。
     */
    private String serviceItemId;


    /**
     * 外部真实操作者账号。
     */
    private String actorId;

    /**
     * SERVICE_CREATED / SERVICE_UPDATED / SERVICE_DISABLED / ENTITLEMENT_GRANTED /
     * ENTITLEMENT_UPDATED / ENTITLEMENT_SUSPENDED / ENTITLEMENT_RESUMED。
     */
    private String eventType;

    /**
     * 操作者范围内管理动作幂等键。
     */
    private String clientActionId;

    /**
     * 动作、目标、期望版本及可写字段的规范化摘要。
     */
    private String requestHash;

    /**
     * schema_version、变更前后值/版本及非空原因，不含凭据。
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private JsonNode details;

    /**
     * 业务变更提交时间。
     */
    private LocalDateTime createdAt;
    /**
     * 教学场所。
     */
    private String roomId;
    /**
     * 教学资产。
     */
    private String deviceId;
}
