package edu.scu.lab.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class Device {
    private Long deviceId;
    private String deviceCode;
    private String deviceName;
    private Integer categoryId;
    private Integer labId;
    private String model;
    private String vendor;
    private LocalDate purchaseDate;
    private BigDecimal price;
    /** NORMAL / MAINTENANCE / SCRAPPED */
    private String status;
    private String remark;
}
