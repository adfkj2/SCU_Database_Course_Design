package edu.scu.lab.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {

    @NotBlank(message = "用户名不能为空")
    @Size(min = 4, max = 32, message = "用户名长度需在 4~32 之间")
    private String username;

    /** 至少 8 位且同时含字母与数字，对应 FR-01 的验收标准。 */
    @NotBlank(message = "密码不能为空")
    @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,32}$", message = "密码需 8~32 位且同时包含字母与数字")
    private String password;

    @NotBlank(message = "姓名不能为空")
    @Size(max = 32)
    private String realName;

    @NotBlank(message = "学号/工号不能为空")
    @Size(max = 20)
    private String userNo;

    @NotBlank(message = "邮箱不能为空")
    @Email(message = "邮箱格式不正确")
    private String email;

    @Pattern(regexp = "^$|^\\d{11}$", message = "手机号需为 11 位数字")
    private String phone;

    private String dept;
}
