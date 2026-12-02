package edu.scu.lab.controller;

import edu.scu.lab.common.ApiResponse;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.dto.AnnouncementVO;
import edu.scu.lab.entity.Announcement;
import edu.scu.lab.security.SecurityUtils;
import edu.scu.lab.service.AnnouncementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/announcements")
@RequiredArgsConstructor
public class AnnouncementController {

    private final AnnouncementService announcementService;

    @GetMapping
    public ApiResponse<PageResult<AnnouncementVO>> list(
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(announcementService.page(category, page, Math.min(Math.max(size, 1), 100)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Announcement> create(@RequestBody Announcement announcement) {
        return ApiResponse.ok(announcementService.create(announcement, SecurityUtils.currentUserId()));
    }

    @PutMapping("/{id}")
    public ApiResponse<Void> update(@PathVariable Long id, @RequestBody Announcement announcement) {
        announcementService.update(id, announcement);
        return ApiResponse.ok();
    }
}
