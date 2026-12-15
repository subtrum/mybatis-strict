package io.github.subtrum.mybatisstrict.sample.basic;

import io.github.subtrum.mybatisstrict.mapper.IdMapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends IdMapper<UserEntity> {}
