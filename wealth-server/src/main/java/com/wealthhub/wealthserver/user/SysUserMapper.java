package com.wealthhub.wealthserver.user;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {
    // username 有唯一约束。用方法引用构造参数化查询，避免拼接用户输入。
    default SysUser findByUsername(String username) {
        return selectOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username));
    }
}
