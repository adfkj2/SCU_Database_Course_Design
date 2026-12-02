package edu.scu.lab.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SysUser {
    private Long userId;
    private String username;
    private String passwordHash;
    private String realName;
    private String userNo;
    private String email;
    private String phone;
    private String dept;
    /** 1 正常，0 停用 */
    private Integer status;
    /** 违约累计分值（冗余列，由触发器维护） */
    private Integer violationCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
