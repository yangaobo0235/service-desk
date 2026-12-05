package com.yangaobo.servicedesk.ticket.model.form.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 登记当前课堂影响及替代措施。
 *
 * @author yangaobo
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TeachingImpactForm extends TicketActionForm {
    /**
     * 当前课堂受影响程度。
     */
    @NotBlank
    @Pattern(regexp = "UNKNOWN|INTERRUPTED|DEGRADED|TEMPORARILY_RESTORED|NORMAL")
    private String teachingImpact;
    /**
     * 继续授课采用的临时措施。
     */
    @Size(max = 500)
    private String workaround;
}
