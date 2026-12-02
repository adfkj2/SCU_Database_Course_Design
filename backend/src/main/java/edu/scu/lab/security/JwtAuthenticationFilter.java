package edu.scu.lab.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.scu.lab.common.ApiResponse;
import edu.scu.lab.common.ErrorCode;
import edu.scu.lab.entity.SysUser;
import edu.scu.lab.mapper.SysUserMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * JWT 认证过滤器。
 *
 * 每次请求都回查数据库中的用户状态，原因见测试用例 TC-P-06：
 * 账号被停用后，其尚未过期的令牌必须立刻失效，不能等到 2 小时后自然过期。
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final SysUserMapper userMapper;
    private final ObjectMapper objectMapper;
    private final TokenBlacklist tokenBlacklist;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            chain.doFilter(request, response);
            return;
        }

        String token = header.substring(7);
        if (tokenBlacklist.isRevoked(token)) {
            writeUnauthorized(response);
            return;
        }

        Claims claims = jwtUtil.parse(token);
        if (claims == null) {
            chain.doFilter(request, response);
            return;
        }

        Long userId = Long.valueOf(claims.getSubject());
        SysUser user = userMapper.findById(userId);
        if (user == null) {
            chain.doFilter(request, response);
            return;
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            // 令牌有效但账号已停用：直接 403，不进入后续链路
            response.setStatus(ErrorCode.FORBIDDEN.getStatus().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            objectMapper.writeValue(response.getWriter(),
                    ApiResponse.error(ErrorCode.FORBIDDEN.getCode(), "账号已停用，请联系管理员", null));
            return;
        }
        List<String> roles = userMapper.findRoleCodes(userId);
        LoginUser principal = new LoginUser(user.getUserId(), user.getUsername(),
                user.getPasswordHash(), user.getRealName(), true, roles);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(auth);

        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(ErrorCode.UNAUTHORIZED.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(),
                ApiResponse.error(ErrorCode.UNAUTHORIZED.getCode(), "令牌已失效，请重新登录", null));
    }
}
