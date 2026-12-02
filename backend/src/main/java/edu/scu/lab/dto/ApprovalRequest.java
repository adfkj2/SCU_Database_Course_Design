package edu.scu.lab.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ApprovalRequest {

    @NotNull(message = "预约ID不能为空")
    private Long reservationId;

    @NotBlank(message = "审批结论不能为空")
    @Pattern(regexp = "APPROVED|REJECTED", message = "审批结论只能是 APPROVED 或 REJECTED")
    private String decision;

    @Size(max = 200, message = "审批意见不能超过 200 字")
    private String comment;
}
