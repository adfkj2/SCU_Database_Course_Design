package edu.scu.lab.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Announcement {
    private Long announcementId;
    private String title;
    private String content;
    private Long publisherId;
    /** GENERAL / MAINTENANCE / POLICY */
    private String category;
    private Integer isTop;
    private LocalDateTime publishTime;
    /** 1 发布，0 下架 */
    private Integer status;
}
