package edu.scu.lab.service;

import edu.scu.lab.common.BizException;
import edu.scu.lab.common.ErrorCode;
import edu.scu.lab.dto.*;
import edu.scu.lab.entity.SysUser;
import edu.scu.lab.mapper.SysUserMapper;
import edu.scu.lab.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    @Transactional
    public UserVO register(RegisterRequest req) {
        if (userMapper.countByUsername(req.getUsername()) > 0) {
            throw new BizException(ErrorCode.DUPLICATE, "用户名已被占用");
        }
        if (userMapper.countByUserNo(req.getUserNo()) > 0) {
            throw new BizException(ErrorCode.DUPLICATE, "学号/工号已注册");
        }
        if (userMapper.countByEmail(req.getEmail()) > 0) {
            throw new BizException(ErrorCode.DUPLICATE, "邮箱已注册");
        }

        SysUser user = new SysUser();
        user.setUsername(req.getUsername());
        // 只存 BCrypt 散列，任何情况下不落明文（NFR-03）
        user.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        user.setRealName(req.getRealName());
        user.setUserNo(req.getUserNo());
        user.setEmail(req.getEmail());
        user.setPhone(req.getPhone() == null || req.getPhone().isBlank() ? null : req.getPhone());
        user.setDept(req.getDept());
        userMapper.insert(user);

        // 注册即获得 STUDENT 角色（FR-01）
        userMapper.grantRole(user.getUserId(), "STUDENT");
        return toVO(userMapper.findById(user.getUserId()));
    }

    public LoginResponse login(LoginRequest req) {
        SysUser user = userMapper.findByUsername(req.getUsername());
        // 无论用户不存在还是密码错误，都返回同一提示，防止用户名枚举（FR-02）
        if (user == null || !passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(ErrorCode.FORBIDDEN, "账号已停用，请联系管理员");
        }

        List<String> roles = userMapper.findRoleCodes(user.getUserId());
        String token = jwtUtil.generate(user.getUserId(), roles);
        return new LoginResponse(token, jwtUtil.getExpireSeconds(), toVO(user, roles));
    }

    public UserVO me(Long userId) {
        SysUser user = userMapper.findById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return toVO(user);
    }

    @Transactional
    public UserVO updateProfile(Long userId, String phone, String email, String dept) {
        if (phone != null && !phone.isBlank() && phone.length() != 11) {
            throw new BizException(ErrorCode.PARAM_INVALID, "手机号需为 11 位");
        }
        if (email != null && !email.isBlank()) {
            SysUser self = userMapper.findById(userId);
            boolean changed = self != null && !email.equals(self.getEmail());
            if (changed && userMapper.countByEmail(email) > 0) {
                throw new BizException(ErrorCode.DUPLICATE, "邮箱已被其他账号使用");
            }
        }
        userMapper.updateProfile(userId, phone, email, dept);
        return me(userId);
    }

    public UserVO toVO(SysUser user) {
        return toVO(user, userMapper.findRoleCodes(user.getUserId()));
    }

    public UserVO toVO(SysUser user, List<String> roles) {
        UserVO vo = new UserVO();
        vo.setUserId(user.getUserId());
        vo.setUsername(user.getUsername());
        vo.setRealName(user.getRealName());
        vo.setUserNo(user.getUserNo());
        vo.setEmail(user.getEmail());
        vo.setPhone(user.getPhone());
        vo.setDept(user.getDept());
        vo.setStatus(user.getStatus());
        vo.setViolationCount(user.getViolationCount());
        vo.setCreatedAt(user.getCreatedAt());
        vo.setRoles(roles);
        return vo;
    }
}
