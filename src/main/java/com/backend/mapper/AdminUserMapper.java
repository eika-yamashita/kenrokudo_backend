package com.backend.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.backend.entity.AdminUserEntity;

@Mapper
public interface AdminUserMapper {
    int countAll();

    AdminUserEntity findByUsername(@Param("username") String username);

    int insert(AdminUserEntity user);

    int updateLastLoginAt(@Param("username") String username);
}
