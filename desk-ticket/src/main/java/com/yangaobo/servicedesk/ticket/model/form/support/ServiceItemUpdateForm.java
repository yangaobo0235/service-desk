package com.yangaobo.servicedesk.ticket.model.form.support;

import com.yangaobo.servicedesk.common.base.IdVersionForm;
import com.yangaobo.servicedesk.common.validator.Identifier;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;

import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * IT服务项目的输入约束。
 *
 * @author yangaobo
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class ServiceItemUpdateForm extends IdVersionForm implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 同一次动作的原请求键。
     */
    @Schema(description = "同一次动作的原请求键。")
    @NotBlank
    @Identifier
    private String clientActionId;

    /**
     * 项目名称。
     */
    @Schema(description = "项目名称。")
    @NotBlank
    @Size(max = 100)
    private String serviceName;

    /**
     * 明确支持环境及排除条件。
     */
    @Schema(description = "明确支持环境及排除条件。")
    @NotBlank
    @Size(max = 5000)
    private String supportScope;

    /**
     * 是否支持现场服务。
     */
    @Schema(description = "是否支持现场服务。")
    @NotNull
    private Boolean onsiteSupported;

    /**
     * 本次变更原因。
     */
    @Schema(description = "本次变更原因。")
    @NotBlank
    @Size(max = 500)
    private String reason;
    /**
     * 可受理的课堂或机房类型。
     */
    @Pattern(regexp = "MULTIMEDIA_CLASSROOM|COMPUTER_LAB|BOTH")
    private String roomScope;
    /**
     * 负责分流的值班队列。
     */
    @Pattern(regexp = "GENERAL|AV|LAB|NETWORK")
    private String dutyQueue;
}
