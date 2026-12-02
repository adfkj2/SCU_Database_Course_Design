package edu.scu.lab.dto;

import lombok.Data;

@Data
public class HeatCell {
    private int weekday;
    private int slot;
    private long cnt;
}
