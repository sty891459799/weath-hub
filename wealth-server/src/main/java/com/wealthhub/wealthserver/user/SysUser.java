package com.wealthhub.wealthserver.user;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

// 仅用于持久层，不直接作为接口响应，避免泄露密码哈希。
@Getter
@Setter
@TableName("sys_user")
public class SysUser {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String username;
    private String email;
    @TableField("password_hash")
    private String passwordHash;
    private Boolean enabled;
}
