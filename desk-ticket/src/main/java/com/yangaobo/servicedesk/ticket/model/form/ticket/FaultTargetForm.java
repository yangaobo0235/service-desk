package com.yangaobo.servicedesk.ticket.model.form.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 处理人核实的原功能复测条件。
 *
 * @author yangaobo
 */
@Data
public class FaultTargetForm {
    /**
     * 核实的原故障地点。
     */
    @NotBlank
    @Size(max = 300)
    private String location;
    /**
     * 原机位。
     */
    @Size(max = 64)
    private String stationCode;
    /**
     * 需恢复的原功能。
     */
    @NotBlank
    @Size(max = 80)
    private String functionKey;
    /**
     * 复现原故障所用输入或操作。
     */
    @NotBlank
    @Size(max = 500)
    private String trigger;
    /**
     * 原目标在该条件下的预期表现。
     */
    @NotBlank
    @Size(max = 500)
    private String expected;
}
