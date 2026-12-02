package edu.scu.lab.service;

import edu.scu.lab.common.BizException;
import edu.scu.lab.common.ErrorCode;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.dto.AnnouncementVO;
import edu.scu.lab.entity.Announcement;
import edu.scu.lab.mapper.AnnouncementMapper;
import edu.scu.lab.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AnnouncementService {

    private final AnnouncementMapper announcementMapper;

    public PageResult<AnnouncementVO> page(String category, int page, int size) {
        int offset = (Math.max(page, 1) - 1) * size;
        List<AnnouncementVO> rows = announcementMapper.page(category, offset, size);
        long total = announcementMapper.countPage(category);
        return new PageResult<>(total, page, size, rows);
    }

    @Transactional
    public Announcement create(Announcement announcement, Long publisherId) {
        requireSysAdmin();
        announcement.setPublisherId(publisherId);
        announcementMapper.insert(announcement);
        return announcementMapper.findById(announcement.getAnnouncementId());
    }

    @Transactional
    public void update(Long id, Announcement announcement) {
        requireSysAdmin();
        if (announcementMapper.findById(id) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "公告不存在");
        }
        // UPDATE 不会回落到列默认值，null 会直接撞 NOT NULL 约束，故在此补齐
        if (announcement.getIsTop() == null) {
            announcement.setIsTop(0);
        }
        if (announcement.getStatus() == null) {
            announcement.setStatus(1);
        }
        if (announcement.getCategory() == null) {
            announcement.setCategory("GENERAL");
        }
        announcement.setAnnouncementId(id);
        announcementMapper.update(announcement);
    }

    private void requireSysAdmin() {
        if (!SecurityUtils.isSysAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅系统管理员可发布或修改公告");
        }
    }
}
