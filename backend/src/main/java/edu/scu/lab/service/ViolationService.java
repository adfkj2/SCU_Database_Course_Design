package edu.scu.lab.service;

import edu.scu.lab.common.BizException;
import edu.scu.lab.common.ErrorCode;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.dto.ViolationVO;
import edu.scu.lab.entity.Reservation;
import edu.scu.lab.entity.Violation;
import edu.scu.lab.mapper.ReservationMapper;
import edu.scu.lab.mapper.SysUserMapper;
import edu.scu.lab.mapper.ViolationMapper;
import edu.scu.lab.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 违规记录（FR-20、BR-07）。
 * 累计扣分与"满 3 分自动停用"由触发器 trg_violation_ai 完成（BUG-02 已修正为单次累加），
 * 应用层只负责录入与校验，不回写 sys_user，避免与触发器重复累加。
 */
@Service
@RequiredArgsConstructor
public class ViolationService {

    private static final Map<String, String> TYPE_LABELS = Map.of(
            "NO_SHOW", "爽约未到",
            "LATE_CANCEL", "临期取消",
            "OVERDUE_RETURN", "设备逾期未还",
            "DAMAGE", "设备损坏",
            "OTHER", "其他违规");

    private static final Set<String> TYPES = TYPE_LABELS.keySet();

    private final ViolationMapper violationMapper;
    private final ReservationMapper reservationMapper;
    private final SysUserMapper userMapper;

    /** 学生只能查自己的违规；管理员与系统管理员可查全部，也可按用户过滤（FR-20）。 */
    public PageResult<ViolationVO> page(Long userId, String type, int page, int size) {
        Long scope = SecurityUtils.isLabAdmin() || SecurityUtils.isSysAdmin()
                ? userId : SecurityUtils.currentUserId();
        int p = Math.max(page, 1);
        List<ViolationVO> rows = violationMapper.page(scope, type, (p - 1) * size, size);
        long total = violationMapper.countPage(scope, type);
        rows.forEach(v -> v.setTypeLabel(TYPE_LABELS.getOrDefault(v.getType(), v.getType())));
        return new PageResult<>(total, p, size, rows);
    }

    @Transactional
    public ViolationVO record(Violation req) {
        SecurityUtils.requireManager();

        if (req.getUserId() == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "违规用户不能为空");
        }
        if (req.getType() == null || !TYPES.contains(req.getType())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "违规类型不合法");
        }
        int points = req.getPoints() == null ? 1 : req.getPoints();
        if (points < 1 || points > 3) {
            throw new BizException(ErrorCode.PARAM_INVALID, "单次扣分需在 1~3 之间");
        }
        if (userMapper.lockId(req.getUserId()) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "违规用户不存在");
        }

        // 关联预约时校验归属，防止把 A 的爽约记到 B 头上
        if (req.getReservationId() != null) {
            Reservation r = reservationMapper.findById(req.getReservationId());
            if (r == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "关联的预约不存在");
            }
            if (!r.getUserId().equals(req.getUserId())) {
                throw new BizException(ErrorCode.BIZ_RULE, "该预约不属于指定用户，请核对后再记录");
            }
            if (violationMapper.countByReservationAndType(req.getReservationId(), req.getType()) > 0) {
                throw new BizException(ErrorCode.DUPLICATE, "该预约已记录过同类违规");
            }
        }

        Violation v = new Violation();
        v.setUserId(req.getUserId());
        v.setReservationId(req.getReservationId());
        v.setType(req.getType());
        v.setDescription(req.getDescription());
        v.setPoints(points);
        v.setRecordedBy(SecurityUtils.currentUserId());
        violationMapper.insert(v);

        ViolationVO vo = violationMapper.findVoById(v.getViolationId());
        vo.setTypeLabel(TYPE_LABELS.getOrDefault(vo.getType(), vo.getType()));
        return vo;
    }
}
