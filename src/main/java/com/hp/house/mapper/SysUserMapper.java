package com.hp.house.mapper;

import com.hp.house.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SysUserMapper {
    SysUser findByUsername(@Param("username") String username);
    SysUser findById(@Param("id") Long id);
    List<SysUser> findAll();
    int countAll();
    int countEnabledAdmins();
    int insert(SysUser user);
    int updatePassword(@Param("id") Long id, @Param("password") String password);
    int updateEnabled(@Param("id") Long id, @Param("enabled") Integer enabled);
    int updatePerms(@Param("id") Long id, @Param("perms") String perms);
    int deleteById(@Param("id") Long id);
}
