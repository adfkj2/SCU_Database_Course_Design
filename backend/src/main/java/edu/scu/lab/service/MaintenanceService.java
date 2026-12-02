package edu.scu.lab.service;

import edu.scu.lab.common.BizException;
import edu.scu.lab.common.ErrorCode;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.dto.MaintenanceVO;
import edu.scu.lab.entity.Device;
import edu.scu.lab.entity.Maintenance;
import edu.scu.lab.mapper.DeviceMapper;
import edu.scu.lab.mapper.MaintenanceMapper;
import edu.scu.lab.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/**
 * 设备报修闭环（FR-18 / FR-19）。
 * 状态机 REPORTED → PROCESSING → DONE，只允许条件更新推进，越级流转一律拒绝。
 * 设备状态由触发器 trg_maintenance_ai / trg_maintenance_au 与报修单同步，应用层不重复写 device.status。
 */
@Service
@RequiredArgsConstructor
public class MaintenanceService {

    private static final Set<String> FAULT_TYPES =
            Set.of("HARDWARE", "SOFTWARE", "NETWORK", "OTHER");

    private final MaintenanceMapper maintenanceMapper;
    private final DeviceMapper deviceMapper;

    public PageResult<MaintenanceVO> page(String status, Integer labId, Long deviceId, int page, int size) {
        int p = Math.max(page, 1);
        int offset = (p - 1) * size;

        // 三级权限的数据级过滤：学生只看自己报的，管理员只看自己所辖实验室的，系统管理员看全部
        Long reporterId = null;
        Long manageBy = null;
        if (SecurityUtils.isSysAdmin()) {
            // 全部
        } else if (SecurityUtils.isLabAdmin()) {
            manageBy = SecurityUtils.currentUserId();
        } else {
            reporterId = SecurityUtils.currentUserId();
        }

        List<MaintenanceVO> rows =
                maintenanceMapper.page(status, labId, deviceId, reporterId, manageBy, offset, size);
        long total = maintenanceMapper.countPage(status, labId, deviceId, reporterId, manageBy);
        return new PageResult<>(total, p, size, rows);
    }

    /** 报修（FR-18）：任何登录用户都可以报障，报障后设备即刻转入维修状态（由触发器完成）。 */
    @Transactional
    public MaintenanceVO report(Maintenance req) {
        if (req.getDeviceId() == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "报修设备不能为空");
        }
        if (req.getFaultType() == null || !FAULT_TYPES.contains(req.getFaultType())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "故障类型只能是 HARDWARE/SOFTWARE/NETWORK/OTHER");
        }
        if (req.getFaultDesc() == null || req.getFaultDesc().isBlank()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "故障描述不能为空");
        }

        Device device = deviceMapper.lockById(req.getDeviceId());
        if (device == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "设备不存在");
        }
        if ("SCRAPPED".equals(device.getStatus())) {
            throw new BizException(ErrorCode.BIZ_RULE, "设备已报废，无需报修");
        }
        if (deviceMapper.countOpenMaintenance(device.getDeviceId()) > 0) {
            throw new BizException(ErrorCode.DUPLICATE, "该设备已有未结单的报修记录，请勿重复提交");
        }

        Maintenance m = new Maintenance();
        m.setDeviceId(device.getDeviceId());
        m.setReporterId(SecurityUtils.currentUserId());
        m.setFaultType(req.getFaultType());
        m.setFaultDesc(req.getFaultDesc().trim());
        maintenanceMapper.insert(m);
        return maintenanceMapper.findVoById(m.getMaintenanceId());
    }

    /** 派单（FR-19）：管理员把待处理工单指派给处理人，状态转 PROCESSING。 */
    @Transactional
    public MaintenanceVO assign(Long id, Long handlerId) {
        SecurityUtils.requireManager();
        Maintenance m = requireExist(id);
        requireManagePermission(id);

        if (!"REPORTED".equals(m.getStatus())) {
            throw new BizException(ErrorCode.STATE_CONFLICT, "只有待处理的报修可以派单");
        }
        Long handler = handlerId == null || handlerId == 0 ? SecurityUtils.currentUserId() : handlerId;
        if (maintenanceMapper.assign(id, handler) == 0) {
            throw new BizException(ErrorCode.STATE_CONFLICT, "该报修状态已变更，请刷新后重试");
        }
        return maintenanceMapper.findVoById(id);
    }

    /** 结单（FR-19）：填写维修费用，状态转 DONE，设备由触发器恢复为 NORMAL。 */
    @Transactional
    public MaintenanceVO finish(Long id, BigDecimal cost) {
        SecurityUtils.requireManager();
        Maintenance m = requireExist(id);
        requireManagePermission(id);

        if (!"PROCESSING".equals(m.getStatus())) {
            throw new BizException(ErrorCode.STATE_CONFLICT, "只有维修中的报修可以结单，请先派单");
        }
        BigDecimal c = cost == null ? BigDecimal.ZERO : cost;
        if (c.signum() < 0) {
            throw new BizException(ErrorCode.PARAM_INVALID, "维修费用不能为负数");
        }
        if (maintenanceMapper.finish(id, c) == 0) {
            throw new BizException(ErrorCode.STATE_CONFLICT, "该报修状态已变更，请刷新后重试");
        }
        return maintenanceMapper.findVoById(id);
    }

    private Maintenance requireExist(Long id) {
        if (maintenanceMapper.lockDeviceByMaintenanceId(id) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "报修记录不存在");
        }
        Maintenance m = maintenanceMapper.findById(id);
        if (m == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "报修记录不存在");
        }
        return m;
    }

    /** 数据级权限：非系统管理员只能处理本人所辖实验室设备的报修。 */
    private void requireManagePermission(Long id) {
        if (SecurityUtils.isSysAdmin()) {
            return;
        }
        Long managerId = maintenanceMapper.findLabManagerId(id);
        if (managerId == null || !managerId.equals(SecurityUtils.currentUserId())) {
            throw new BizException(ErrorCode.DATA_FORBIDDEN, "只能处理本人所辖实验室设备的报修");
        }
    }
}
