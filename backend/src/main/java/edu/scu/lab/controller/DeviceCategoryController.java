package edu.scu.lab.controller;

import edu.scu.lab.common.ApiResponse;
import edu.scu.lab.dto.DeviceCategoryVO;
import edu.scu.lab.entity.DeviceCategory;
import edu.scu.lab.service.DeviceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/device-categories")
@RequiredArgsConstructor
public class DeviceCategoryController {

    private final DeviceService deviceService;

    @GetMapping
    public ApiResponse<List<DeviceCategoryVO>> tree() {
        return ApiResponse.ok(deviceService.categoryTree());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<DeviceCategory> create(@RequestBody DeviceCategory category) {
        return ApiResponse.ok(deviceService.createCategory(category));
    }

    @PutMapping("/{id}")
    public ApiResponse<Void> update(@PathVariable Integer id, @RequestBody DeviceCategory category) {
        deviceService.updateCategory(id, category);
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Integer id) {
        deviceService.deleteCategory(id);
        return ApiResponse.ok();
    }
}
