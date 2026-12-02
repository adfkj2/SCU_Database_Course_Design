package edu.scu.lab.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class UserVO {
    private Long userId;
    private String username;
    private String realName;
    private String userNo;
    private String email;
    private String phone;
    private String dept;
    private Integer status;
    private Integer violationCount;
    private LocalDateTime createdAt;
    private List<String> roles;
}
