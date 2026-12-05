package com.yangaobo.servicedesk.ticket.model.form.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 登记当前轮次原功能的实际复测。
 *
 * @author yangaobo
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TicketRetestForm extends TicketActionForm {
    /**
     * 处理人实际核对的目标摘要。
     */
    @NotBlank
    @Pattern(regexp = "[a-f0-9]{64}")
    private String targetDigest;
    /**
     * 维修轮次。
     */
    @NotNull
    @Positive
    private Integer repairRound;
    /**
     * 表单展示时的诊断环境版本。
     */
    @NotNull
    private Long diagnosisContextVersion;
    /**
     * 去除个人信息的实际观测。
     */
    @NotBlank
    @Size(max = 1000)
    private String observed;
    /**
     * 本次原功能复测结果。
     */
    @NotBlank
    @Pattern(regexp = "PASS|FAIL|INCONCLUSIVE")
    private String outcome;
}
