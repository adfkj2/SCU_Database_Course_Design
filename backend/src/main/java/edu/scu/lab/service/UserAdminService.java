package edu.scu.lab.service;

import edu.scu.lab.common.BizException;
import edu.scu.lab.common.ErrorCode;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.dto.AdminUserRequest;
import edu.scu.lab.dto.UserVO;
import edu.scu.lab.entity.SysUser;
import edu.scu.lab.mapper.SysUserMapper;
import edu.scu.lab.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 用户与角色管理（U-01 ~ U-04），仅系统管理员可用。
 * 三条自我保护规则：不能停用自己、不能摘掉自己的 SYS_ADMIN、不能删除最后一个系统管理员。
 */
@Service
@RequiredArgsConstructor
public class UserAdminService {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public PageResult<UserVO> page(String keyword, String roleCode, int page, int size) {
        requireSysAdmin();
        int p = Math.max(page, 1);
        List<UserVO> rows = userMapper.page(keyword, roleCode, (p - 1) * size, size);
        rows.forEach(v -> v.setRoles(userMapper.findRoleCodes(v.getUserId())));
        long total = userMapper.countPage(keyword, roleCode);
        return new PageResult<>(total, p, size, rows);
    }

    public List<String> roleCodes() {
        requireSysAdmin();
        return userMapper.listRoleCodes();
    }

    @Transactional
    public UserVO create(AdminUserRequest req) {
        requireSysAdmin();
        if (req.getPassword() == null || req.getPassword().length() < 8) {
            throw new BizException(ErrorCode.PARAM_INVALID, "新建账号必须设置至少 8 位密码");
        }
        if (userMapper.countByUsername(req.getUsername()) > 0) {
            throw new BizException(ErrorCode.DUPLICATE, "用户名已被占用");
        }
        if (userMapper.countByUserNo(req.getUserNo()) > 0) {
            throw new BizException(ErrorCode.DUPLICATE, "学号/工号已注册");
        }
        if (req.getEmail() != null && !req.getEmail().isBlank() && userMapper.countByEmail(req.getEmail()) > 0) {
            throw new BizException(ErrorCode.DUPLICATE, "邮箱已注册");
        }

        SysUser user = new SysUser();
        user.setUsername(req.getUsername().trim());
        user.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        user.setRealName(req.getRealName().trim());
        user.setUserNo(req.getUserNo().trim());
        user.setEmail(blankToNull(req.getEmail()));
        user.setPhone(blankToNull(req.getPhone()));
        user.setDept(blankToNull(req.getDept()));
        userMapper.insert(user);

        List<String> roles = (req.getRoles() == null || req.getRoles().isEmpty())
                ? List.of("STUDENT") : req.getRoles();
        for (String code : roles) {
            if (userMapper.countRole(code) == 0) {
                throw new BizException(ErrorCode.PARAM_INVALID, "角色不存在：" + code);
            }
            userMapper.grantRole(user.getUserId(), code);
        }
        if (req.getStatus() != null && req.getStatus() == 0) {
            userMapper.updateStatus(user.getUserId(), 0);
        }
        return toVO(user.getUserId());
    }

    @Transactional
    public UserVO update(Long id, AdminUserRequest req) {
        requireSysAdmin();
        SysUser exists = requireUser(id);
        if (req.getEmail() != null && !req.getEmail().isBlank()
                && userMapper.countEmailExcluding(req.getEmail(), id) > 0) {
            throw new BizException(ErrorCode.DUPLICATE, "邮箱已被其他账号使用");
        }
        userMapper.updateByAdmin(id,
                req.getRealName() == null ? exists.getRealName() : req.getRealName(),
                req.getDept(),
                blankToNull(req.getEmail()),
                blankToNull(req.getPhone()));

        if (req.getRoles() != null && !req.getRoles().isEmpty()) {
            List<String> current = userMapper.findRoleCodes(id);
            if (id.equals(SecurityUtils.currentUserId()) && !req.getRoles().contains("SYS_ADMIN")
                    && current.contains("SYS_ADMIN")) {
                throw new BizException(ErrorCode.BIZ_RULE, "不能摘掉自己的系统管理员角色");
            }
            for (String code : req.getRoles()) {
                if (userMapper.countRole(code) == 0) {
                    throw new BizException(ErrorCode.PARAM_INVALID, "角色不存在：" + code);
                }
            }
            userMapper.deleteRoles(id);
            for (String code : req.getRoles()) {
                userMapper.grantRole(id, code);
            }
        }

        if (req.getPassword() != null && !req.getPassword().isBlank()) {
            if (req.getPassword().length() < 8) {
                throw new BizException(ErrorCode.PARAM_INVALID, "密码至少 8 位");
            }
            userMapper.updatePassword(id, passwordEncoder.encode(req.getPassword()));
        }
        return toVO(id);
    }

    @Transactional
    public void changeStatus(Long id, Integer status) {
        requireSysAdmin();
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "状态只能是 0（停用）或 1（启用）");
        }
        requireUser(id);
        if (status == 0 && id.equals(SecurityUtils.currentUserId())) {
            throw new BizException(ErrorCode.BIZ_RULE, "不能停用自己的账号");
        }
        userMapper.updateStatus(id, status);
    }

    @Transactional
    public void resetPassword(Long id, String rawPassword) {
        requireSysAdmin();
        requireUser(id);
        if (rawPassword == null || rawPassword.length() < 8) {
            throw new BizException(ErrorCode.PARAM_INVALID, "密码至少 8 位");
        }
        userMapper.updatePassword(id, passwordEncoder.encode(rawPassword));
    }

    private UserVO toVO(Long id) {
        SysUser u = userMapper.findById(id);
        UserVO vo = new UserVO();
        vo.setUserId(u.getUserId());
        vo.setUsername(u.getUsername());
        vo.setRealName(u.getRealName());
        vo.setUserNo(u.getUserNo());
        vo.setEmail(u.getEmail());
        vo.setPhone(u.getPhone());
        vo.setDept(u.getDept());
        vo.setStatus(u.getStatus());
        vo.setViolationCount(u.getViolationCount());
        vo.setCreatedAt(u.getCreatedAt());
        vo.setRoles(userMapper.findRoleCodes(id));
        return vo;
    }

    private SysUser requireUser(Long id) {
        SysUser u = userMapper.findById(id);
        if (u == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return u;
    }

    private void requireSysAdmin() {
        if (!SecurityUtils.isSysAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅系统管理员可管理用户与角色");
        }
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
