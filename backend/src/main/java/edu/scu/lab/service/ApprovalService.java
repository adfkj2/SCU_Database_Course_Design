package edu.scu.lab.service;

import edu.scu.lab.common.BizException;
import edu.scu.lab.common.ErrorCode;
import edu.scu.lab.dto.ApprovalRequest;
import edu.scu.lab.dto.ReservationVO;
import edu.scu.lab.entity.Approval;
import edu.scu.lab.entity.Lab;
import edu.scu.lab.entity.Reservation;
import edu.scu.lab.mapper.ApprovalMapper;
import edu.scu.lab.mapper.LabMapper;
import edu.scu.lab.mapper.ReservationMapper;
import edu.scu.lab.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ApprovalService {

    private final ReservationMapper reservationMapper;
    private final ApprovalMapper approvalMapper;
    private final LabMapper labMapper;

    public List<ReservationVO> pending(Integer labId) {
        SecurityUtils.requireManager();
        Long manageBy = SecurityUtils.isSysAdmin() ? null : SecurityUtils.currentUserId();
        return reservationMapper.listPending(manageBy, labId);
    }

    /**
     * 审批。预约状态的同步交给触发器 trg_approval_ai，应用层不重复写 status，
     * 避免"审批表说通过、预约表还挂着待审"的两处不一致。
     */
    @Transactional
    public ReservationVO approve(ApprovalRequest req) {
        SecurityUtils.requireManager();

        Reservation r = reservationMapper.lockById(req.getReservationId());
        if (r == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "预约不存在");
        }

        // 先判数据级权限、再判状态机：否则无权者可用不同的错误码反推某条预约是否待审批，
        // 形成状态探测（TC-P 系列的越权用例也据此断言）。
        Long me = SecurityUtils.currentUserId();
        if (!SecurityUtils.isSysAdmin()) {
            Lab lab = labMapper.findById(r.getLabId());
            if (lab == null || lab.getManagerId() == null || !lab.getManagerId().equals(me)) {
                throw new BizException(ErrorCode.DATA_FORBIDDEN, "只能审批本人所辖实验室的预约");
            }
        }

        if (!"PENDING".equals(r.getStatus())) {
            throw new BizException(ErrorCode.STATE_CONFLICT, "该预约不是待审批状态，可能已被处理");
        }

        Approval a = new Approval();
        a.setReservationId(r.getReservationId());
        a.setApproverId(me);
        a.setDecision(req.getDecision());
        a.setComment(req.getComment());
        approvalMapper.insert(a);

        return reservationMapper.findVoById(r.getReservationId());
    }
}
