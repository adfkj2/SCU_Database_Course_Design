package edu.scu.lab.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class DeviceCategoryVO {
    private Integer categoryId;
    private String categoryName;
    private Integer parentId;
    private String description;
    private List<DeviceCategoryVO> children = new ArrayList<>();
}
