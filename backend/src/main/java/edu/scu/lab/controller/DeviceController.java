package edu.scu.lab.controller;

import edu.scu.lab.common.ApiResponse;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.dto.DeviceVO;
import edu.scu.lab.entity.Device;
import edu.scu.lab.service.DeviceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/devices")
@RequiredArgsConstructor
public class DeviceController {

    private final DeviceService deviceService;

    @GetMapping
    public ApiResponse<PageResult<DeviceVO>> list(
            @RequestParam(required = false) Integer categoryId,
            @RequestParam(required = false) Integer labId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(deviceService.page(categoryId, labId, status, keyword,
                page, Math.min(Math.max(size, 1), 100)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Device> create(@RequestBody Device device) {
        return ApiResponse.ok(deviceService.create(device));
    }

    @PutMapping("/{id}")
    public ApiResponse<Void> update(@PathVariable Long id, @RequestBody Device device) {
        deviceService.update(id, device);
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        deviceService.delete(id);
        return ApiResponse.ok();
    }

    /** 报废：状态单向，不可逆。 */
    @PutMapping("/{id}/scrap")
    public ApiResponse<Void> scrap(@PathVariable Long id, @RequestBody Map<String, String> body) {
        deviceService.scrap(id, body.getOrDefault("remark", "报废"));
        return ApiResponse.ok();
    }
}
