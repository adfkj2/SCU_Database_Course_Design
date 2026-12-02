package edu.scu.lab.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 单个时段的可选状态。OUT_OF_WINDOW 表示超出实验室开放窗口，前端应置灰且不可提交。
 */
@Data
@AllArgsConstructor
public class SlotAvailabilityVO {

    public static final String FREE = "FREE";
    public static final String OCCUPIED = "OCCUPIED";
    public static final String OUT_OF_WINDOW = "OUT_OF_WINDOW";

    private int slot;
    private String label;
    private String state;
}
