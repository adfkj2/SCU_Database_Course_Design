package edu.scu.lab.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class ReservationCreateRequest {

    @NotNull(message = "实验室不能为空")
    private Integer labId;

    @NotNull(message = "使用日期不能为空")
    @FutureOrPresent(message = "预约日期不能早于今天")
    private LocalDate reserveDate;

    @NotNull(message = "起始时段不能为空")
    @Min(value = 1, message = "起始时段需在 1~6 之间")
    @Max(value = 6, message = "起始时段需在 1~6 之间")
    private Integer startSlot;

    @NotNull(message = "结束时段不能为空")
    @Min(value = 1, message = "结束时段需在 1~6 之间")
    @Max(value = 6, message = "结束时段需在 1~6 之间")
    private Integer endSlot;

    @NotBlank(message = "使用事由不能为空")
    @Size(max = 200, message = "使用事由不能超过 200 字")
    private String purpose;

    @NotNull(message = "使用人数不能为空")
    @Min(value = 1, message = "使用人数至少为 1")
    private Integer attendeeCount;

    /** 可选：本次预约需要借用的设备。 */
    private List<Long> deviceIds;
}
