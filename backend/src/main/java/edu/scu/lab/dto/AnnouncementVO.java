package edu.scu.lab.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AnnouncementVO {
    private Long announcementId;
    private String title;
    private String content;
    private Long publisherId;
    private String publisherName;
    private String category;
    private Integer isTop;
    private LocalDateTime publishTime;
    private Integer status;
}
