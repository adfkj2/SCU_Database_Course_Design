package edu.scu.lab.controller;

import edu.scu.lab.common.ApiResponse;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.dto.LabVO;
import edu.scu.lab.dto.SlotAvailabilityVO;
import edu.scu.lab.entity.Lab;
import edu.scu.lab.service.LabService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/labs")
@RequiredArgsConstructor
public class LabController {

    private final LabService labService;

    @GetMapping
    public ApiResponse<PageResult<LabVO>> list(
            @RequestParam(required = false) String building,
            @RequestParam(required = false) String labType,
            @RequestParam(required = false) Integer minCapacity,
            @RequestParam(defaultValue = "true") boolean onlyOpen,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(labService.page(building, labType, minCapacity, onlyOpen, page, cap(size)));
    }

    @GetMapping("/{id}")
    public ApiResponse<LabVO> detail(@PathVariable Integer id) {
        return ApiResponse.ok(labService.detail(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<LabVO> create(@Valid @RequestBody Lab lab) {
        return ApiResponse.ok(labService.create(lab));
    }

    @PutMapping("/{id}")
    public ApiResponse<LabVO> update(@PathVariable Integer id, @Valid @RequestBody Lab lab) {
        return ApiResponse.ok(labService.update(id, lab));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Integer id) {
        labService.delete(id);
        return ApiResponse.ok();
    }

    /** 可用时段：前端据此渲染 6 格时段选择器（FREE / OCCUPIED / OUT_OF_WINDOW）。 */
    @GetMapping("/{id}/availability")
    public ApiResponse<List<SlotAvailabilityVO>> availability(
            @PathVariable Integer id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.ok(labService.availability(id, date));
    }

    private int cap(int size) {
        return Math.min(Math.max(size, 1), 100);
    }
}
