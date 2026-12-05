package com.yangaobo.servicedesk.ticket.model.form.support;

import com.yangaobo.servicedesk.common.validator.Identifier;
import jakarta.validation.constraints.*;
import lombok.Data;

/**
 * 教学场所登记与修改表单。
 *
 * @author yangaobo
 */
@Data
public class TeachingSpaceForm {
    /**
     * 业务标识。
     */
    @Identifier
    private String id;
    /**
     * 所属学校。
     */
    @NotBlank
    @Identifier
    private String schoolId;
    /**
     * 本次动作键。
     */
    @NotBlank
    @Identifier
    private String clientActionId;
    /**
     * 校内场所代码。
     */
    @NotBlank
    @Size(max = 64)
    private String roomCode;
    /**
     * 场所类型。
     */
    @NotBlank
    @Pattern(regexp = "MULTIMEDIA_CLASSROOM|COMPUTER_LAB")
    private String roomKind;
    /**
     * 场所名称。
     */
    @NotBlank
    @Size(max = 80)
    private String roomLabel;
    /**
     * 校区。
     */
    @NotBlank
    @Size(max = 80)
    private String campusName;
    /**
     * 楼栋。
     */
    @NotBlank
    @Size(max = 80)
    private String buildingName;
    /**
     * 值班区域。
     */
    @NotBlank
    @Pattern(regexp = "[A-Z0-9_-]{1,32}")
    private String serviceAreaCode;
    /**
     * 变更原因。
     */
    @NotBlank
    @Size(max = 500)
    private String reason;
    /**
     * 修改须匹配当前版本。
     */
    @PositiveOrZero
    private Long rowVersion;
}
