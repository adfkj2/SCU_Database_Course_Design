package edu.scu.lab.service;

import edu.scu.lab.common.BizException;
import edu.scu.lab.common.ErrorCode;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.common.SlotTime;
import edu.scu.lab.dto.ReservationCreateRequest;
import edu.scu.lab.dto.ReservationVO;
import edu.scu.lab.entity.Device;
import edu.scu.lab.entity.Lab;
import edu.scu.lab.entity.Reservation;
import edu.scu.lab.mapper.ApprovalMapper;
import edu.scu.lab.mapper.DeviceMapper;
import edu.scu.lab.mapper.LabMapper;
import edu.scu.lab.mapper.ReservationMapper;
import edu.scu.lab.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ReservationService {

    /** BR-12：单次预约不超过 2 个连续时段（策略规则，由服务层校验）。 */
    private static final int MAX_SLOTS_PER_BOOKING = 2;
    /** BR-03：最多提前 14 天。 */
    private static final int MAX_ADVANCE_DAYS = 14;

    private final ReservationMapper reservationMapper;
    private final LabMapper labMapper;
    private final DeviceMapper deviceMapper;
    private final ApprovalMapper approvalMapper;

    /**
     * 提交预约。
     *
     * 并发正确性的两层保障：
     * 1) 先对 lab 行加排他锁，把同一实验室的提交串行化（锁粒度是单行，不阻塞其他实验室）；
     * 2) 数据库触发器 trg_reservation_bi 无条件复查冲突，防止绕过应用层直接写库。
     * 详见 SPEC-02 6.7 与 6.5.1。
     */
    @Transactional
    public ReservationVO create(ReservationCreateRequest req, Long userId) {
        Lab lab = labMapper.lockById(req.getLabId());
        if (lab == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "实验室不存在");
        }
        applyBookingRules(lab, req, null);

        Reservation r = new Reservation();
        r.setUserId(userId);
        r.setLabId(req.getLabId());
        r.setReserveDate(req.getReserveDate());
        r.setStartSlot(req.getStartSlot());
        r.setEndSlot(req.getEndSlot());
        r.setPurpose(req.getPurpose());
        r.setAttendeeCount(req.getAttendeeCount());
        r.setStatus("PENDING");
        reservationMapper.insert(r);

        attachDevices(r.getReservationId(), req.getLabId(), req.getDeviceIds());
        return reservationMapper.findVoById(r.getReservationId());
    }

    public PageResult<ReservationVO> list(Integer labId, String status, LocalDate startDate,
                                          LocalDate endDate, int page, int size) {
        Long me = SecurityUtils.currentUserId();
        Long userId = null;
        Long manageBy = null;
        if (SecurityUtils.isSysAdmin()) {
            // 系统管理员看全部
        } else if (SecurityUtils.isLabAdmin()) {
            manageBy = me;
        } else {
            userId = me;
        }

        int offset = (Math.max(page, 1) - 1) * size;
        List<ReservationVO> rows = reservationMapper.page(userId, manageBy, labId, status,
                startDate, endDate, offset, size);
        long total = reservationMapper.countPage(userId, manageBy, labId, status, startDate, endDate);
        return new PageResult<>(total, page, size, rows);
    }

    public ReservationVO detail(Long id) {
        ReservationVO vo = reservationMapper.findVoById(id);
        if (vo == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "预约不存在");
        }
        requireReadPermission(vo);
        return vo;
    }

    /**
     * 改期。遵守 FR-12：审核通过后改期须重新审批，
     * 因此这里删除原审批结论（否则会撞 uk_approval_res 唯一约束）。
     */
    @Transactional
    public ReservationVO reschedule(Long id, ReservationCreateRequest req) {
        Reservation exist = reservationMapper.lockById(id);
        if (exist == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "预约不存在");
        }
        requireOwner(exist);
        requireActive(exist);

        if (!exist.getLabId().equals(req.getLabId())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "改期时不能变更实验室");
        }
        Lab lab = labMapper.lockById(exist.getLabId());
        if (lab == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "实验室不存在");
        }
        applyBookingRules(lab, req, id);

        approvalMapper.deleteByReservation(id);
        reservationMapper.reschedule(id, req.getReserveDate(), req.getStartSlot(), req.getEndSlot(),
                req.getPurpose(), req.getAttendeeCount());
        if (req.getDeviceIds() != null) {
            reservationMapper.deleteDevices(id);
            attachDevices(id, exist.getLabId(), req.getDeviceIds());
        }
        return reservationMapper.findVoById(id);
    }

    @Transactional
    public void cancel(Long id) {
        Reservation exist = reservationMapper.lockById(id);
        if (exist == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "预约不存在");
        }
        requireOwner(exist);

        // 条件更新 + 影响行数判断，避免与并发审批互相覆盖（SPEC-02 8.2）
        int rows = reservationMapper.updateStatusIfActive(id, "CANCELLED");
        if (rows == 0) {
            throw new BizException(ErrorCode.STATE_CONFLICT, "该预约已终结，无法取消");
        }
    }

    @Transactional
    public void finish(Long id) {
        SecurityUtils.requireManager();
        Reservation r = reservationMapper.findById(id);
        if (r == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "预约不存在");
        }
        // 数据级权限：管理员只能核销本人所辖实验室的预约（与审批保持同一判定口径）
        if (!SecurityUtils.isSysAdmin()) {
            Lab lab = labMapper.findById(r.getLabId());
            if (lab == null || lab.getManagerId() == null
                    || !lab.getManagerId().equals(SecurityUtils.currentUserId())) {
                throw new BizException(ErrorCode.DATA_FORBIDDEN, "只能核销本人所辖实验室的预约");
            }
        }
        int rows = reservationMapper.finish(id);
        if (rows == 0) {
            throw new BizException(ErrorCode.STATE_CONFLICT, "只有已通过的预约可以核销");
        }
    }

    // ------------------------------------------------------------------ 规则

    private void applyBookingRules(Lab lab, ReservationCreateRequest req, Long excludeId) {
        int start = req.getStartSlot();
        int end = req.getEndSlot();
        if (start > end) {
            // 与"单次 ≤2 时段"同属时段组合的语义约束，统一走 BIZ_RULE(422/42201)，
            // 保持接口契约中 POST /reservations 只声明 201/409/422 的一致性。
            throw new BizException(ErrorCode.BIZ_RULE, "起始时段不能晚于结束时段");
        }
        if (end - start + 1 > MAX_SLOTS_PER_BOOKING) {
            throw new BizException(ErrorCode.BIZ_RULE, "单次预约不得超过 2 个连续时段");
        }
        if (lab.getStatus() == null || lab.getStatus() != 1) {
            throw new BizException(ErrorCode.BIZ_RULE, "BR-04: 该实验室已停用，不接受预约");
        }
        if (req.getAttendeeCount() > lab.getCapacity()) {
            throw new BizException(ErrorCode.BIZ_RULE, "BR-04: 使用人数超过实验室额定容量");
        }

        LocalDate today = LocalDate.now();
        if (req.getReserveDate().isBefore(today)) {
            throw new BizException(ErrorCode.BIZ_RULE, "BR-02: 预约日期不能早于今天");
        }
        if (req.getReserveDate().isAfter(today.plusDays(MAX_ADVANCE_DAYS))) {
            throw new BizException(ErrorCode.BIZ_RULE, "BR-03: 仅可预约未来 " + MAX_ADVANCE_DAYS + " 天内的时段");
        }
        if (SlotTime.start(start).isBefore(lab.getOpenStart()) || SlotTime.end(end).isAfter(lab.getOpenEnd())) {
            throw new BizException(ErrorCode.BIZ_RULE, "BR-09: 预约时段超出实验室开放时间");
        }

        int conflict = reservationMapper.countConflict(req.getLabId(), req.getReserveDate(),
                start, end, excludeId);
        if (conflict > 0) {
            throw new BizException(ErrorCode.SLOT_CONFLICT,
                    ErrorCode.SLOT_CONFLICT.getDefaultMessage(),
                    Map.of("conflictSlots", conflictingSlots(req.getLabId(), req.getReserveDate(), start, end)));
        }
    }

    private List<Integer> conflictingSlots(Integer labId, LocalDate date, int start, int end) {
        List<Integer> slots = new ArrayList<>();
        List<Reservation> booked = reservationMapper.findBookedRanges(labId, date);
        for (int slot = start; slot <= end; slot++) {
            final int s = slot;
            if (booked.stream().anyMatch(r -> r.getStartSlot() <= s && r.getEndSlot() >= s)) {
                slots.add(s);
            }
        }
        return slots;
    }

    private void attachDevices(Long reservationId, Integer labId, List<Long> deviceIds) {
        if (deviceIds == null || deviceIds.isEmpty()) {
            return;
        }
        for (Long deviceId : deviceIds) {
            Device device = deviceMapper.findById(deviceId);
            if (device == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "设备不存在：" + deviceId);
            }
            if (!device.getLabId().equals(labId)) {
                throw new BizException(ErrorCode.BIZ_RULE, "设备不属于该实验室：" + device.getDeviceCode());
            }
            if ("SCRAPPED".equals(device.getStatus())) {
                throw new BizException(ErrorCode.BIZ_RULE, "设备已报废，不可借用：" + device.getDeviceCode());
            }
        }
        reservationMapper.insertDevices(reservationId, deviceIds);
    }

    // ------------------------------------------------------------------ 权限

    private void requireOwner(Reservation r) {
        if (!r.getUserId().equals(SecurityUtils.currentUserId())) {
            throw new BizException(ErrorCode.DATA_FORBIDDEN, "只能操作本人的预约");
        }
    }

    private void requireActive(Reservation r) {
        if (List.of("REJECTED", "CANCELLED", "FINISHED").contains(r.getStatus())) {
            throw new BizException(ErrorCode.STATE_CONFLICT, "该预约已终结，状态不可变更");
        }
    }

    private void requireReadPermission(ReservationVO vo) {
        if (vo.getUserId().equals(SecurityUtils.currentUserId())) {
            return;
        }
        if (!SecurityUtils.isLabAdmin()) {
            throw new BizException(ErrorCode.DATA_FORBIDDEN, "无权查看该预约");
        }
        if (SecurityUtils.isSysAdmin()) {
            return;
        }
        Lab lab = labMapper.findById(vo.getLabId());
        if (lab == null || lab.getManagerId() == null
                || !lab.getManagerId().equals(SecurityUtils.currentUserId())) {
            throw new BizException(ErrorCode.DATA_FORBIDDEN, "只能查看本人所辖实验室的预约");
        }
    }
}
