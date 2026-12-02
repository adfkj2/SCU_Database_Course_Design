package edu.scu.lab.entity;

import lombok.Data;

@Data
public class DeviceCategory {
    private Integer categoryId;
    private String categoryName;
    private Integer parentId;
    private String description;
}
