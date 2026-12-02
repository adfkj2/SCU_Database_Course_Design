package edu.scu.lab.service;

import edu.scu.lab.common.BizException;
import edu.scu.lab.common.ErrorCode;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.common.SlotTime;
import edu.scu.lab.dto.LabVO;
import edu.scu.lab.dto.SlotAvailabilityVO;
import edu.scu.lab.entity.Lab;
import edu.scu.lab.entity.Reservation;
import edu.scu.lab.mapper.LabMapper;
import edu.scu.lab.mapper.ReservationMapper;
import edu.scu.lab.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LabService {

    private final LabMapper labMapper;
    private final ReservationMapper reservationMapper;

    public PageResult<LabVO> page(String building, String labType, Integer minCapacity,
                                  boolean onlyOpen, int page, int size) {
        int offset = (Math.max(page, 1) - 1) * size;
        List<LabVO> rows = labMapper.page(building, labType, minCapacity, onlyOpen, offset, size);
        long total = labMapper.countPage(building, labType, minCapacity, onlyOpen);
        return new PageResult<>(total, page, size, rows);
    }

    public LabVO detail(Integer id) {
        LabVO vo = labMapper.findVoById(id);
        if (vo == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "实验室不存在");
        }
        return vo;
    }

    @Transactional
    public LabVO create(Lab lab) {
        SecurityUtils.requireManager();
        validate(lab);
        labMapper.insert(lab);
        return labMapper.findVoById(lab.getLabId());
    }

    @Transactional
    public LabVO update(Integer id, Lab lab) {
        Lab exists = labMapper.lockById(id);
        if (exists == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "实验室不存在");
        }
        requireManagePermission(exists);
        lab.setLabId(id);
        validate(lab);
        labMapper.update(lab);
        return labMapper.findVoById(id);
    }

    @Transactional
    public void delete(Integer id) {
        Lab exists = labMapper.lockById(id);
        if (exists == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "实验室不存在");
        }
        requireManagePermission(exists);
        // 外键为 RESTRICT：存在设备或预约时数据库会拒绝，这里给出更贴切的提示
        labMapper.delete(id);
    }

    /**
     * 查询某日各时段的可选状态。
     * OUT_OF_WINDOW 的判定复用 SlotTime 的时段边界，保证与触发器 BR-09 口径一致。
     */
    public List<SlotAvailabilityVO> availability(Integer labId, LocalDate date) {
        Lab lab = labMapper.findById(labId);
        if (lab == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "实验室不存在");
        }
        List<Reservation> booked = reservationMapper.findBookedRanges(labId, date);

        List<SlotAvailabilityVO> result = new ArrayList<>(SlotTime.SLOT_COUNT);
        for (int slot = 1; slot <= SlotTime.SLOT_COUNT; slot++) {
            LocalTime s = SlotTime.start(slot);
            LocalTime e = SlotTime.end(slot);
            final int current = slot;
            String state;
            if (lab.getStatus() == null || lab.getStatus() != 1
                    || s.isBefore(lab.getOpenStart()) || e.isAfter(lab.getOpenEnd())) {
                state = SlotAvailabilityVO.OUT_OF_WINDOW;
            } else if (booked.stream().anyMatch(r -> r.getStartSlot() <= current && r.getEndSlot() >= current)) {
                state = SlotAvailabilityVO.OCCUPIED;
            } else {
                state = SlotAvailabilityVO.FREE;
            }
            result.add(new SlotAvailabilityVO(slot, SlotTime.label(slot), state));
        }
        return result;
    }

    private void validate(Lab lab) {
        if (lab.getCapacity() == null || lab.getCapacity() < 1 || lab.getCapacity() > 500) {
            throw new BizException(ErrorCode.PARAM_INVALID, "容量需在 1~500 之间");
        }
        if (lab.getOpenStart() == null || lab.getOpenEnd() == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "开放时间不能为空（openStart / openEnd）");
        }
        if (!lab.getOpenStart().isBefore(lab.getOpenEnd())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "开放窗口不合法（起始须早于结束）");
        }
    }

    /** 数据级权限：非系统管理员只能维护自己负责的实验室（SPEC-02 8.3）。 */
    private void requireManagePermission(Lab lab) {
        SecurityUtils.requireManager();
        if (SecurityUtils.isSysAdmin()) {
            return;
        }
        Long me = SecurityUtils.currentUserId();
        if (lab.getManagerId() == null || !lab.getManagerId().equals(me)) {
            throw new BizException(ErrorCode.DATA_FORBIDDEN, "只能维护本人所辖的实验室");
        }
    }
}
