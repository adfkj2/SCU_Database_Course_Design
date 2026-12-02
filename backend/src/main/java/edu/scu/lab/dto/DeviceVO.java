package edu.scu.lab.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class DeviceVO {
    private Long deviceId;
    private String deviceCode;
    private String deviceName;
    private Integer categoryId;
    private String categoryName;
    private Integer labId;
    private String labName;
    private String model;
    private String vendor;
    private LocalDate purchaseDate;
    private BigDecimal price;
    private String status;
    private String remark;
}
