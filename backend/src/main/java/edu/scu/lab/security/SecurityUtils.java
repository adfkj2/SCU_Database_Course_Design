package edu.scu.lab.security;

import edu.scu.lab.common.BizException;
import edu.scu.lab.common.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

/**
 * 从 SecurityContext 取当前用户的便捷入口。
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static LoginUser current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof LoginUser lu)) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return lu;
    }

    public static Long currentUserId() {
        return current().getUserId();
    }

    public static List<String> currentRoles() {
        return current().getRoles();
    }

    public static boolean hasRole(String role) {
        return current().getRoles().contains(role);
    }

    public static boolean isSysAdmin() {
        return hasRole("SYS_ADMIN");
    }

    public static boolean isLabAdmin() {
        return hasRole("LAB_ADMIN") || isSysAdmin();
    }

    /** 是否具备管理端能力（实验室维护、审批、统计）。 */
    public static void requireManager() {
        if (!isLabAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
    }
}
