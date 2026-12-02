package edu.scu.lab.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 系统管理员创建/维护账号的入参（U-01 ~ U-04）。 */
@Data
public class AdminUserRequest {

    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 30, message = "用户名长度需在 3~30 之间")
    private String username;

    @Size(min = 8, max = 32, message = "密码长度需在 8~32 之间")
    private String password;

    @NotBlank(message = "姓名不能为空")
    private String realName;

    @NotBlank(message = "学号/工号不能为空")
    private String userNo;

    @Email(message = "邮箱格式不正确")
    private String email;

    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    private String dept;

    /** 角色编码列表，缺省为 STUDENT。 */
    private List<String> roles;

    /** 1 启用 / 0 停用，缺省启用。 */
    private Integer status;
}
