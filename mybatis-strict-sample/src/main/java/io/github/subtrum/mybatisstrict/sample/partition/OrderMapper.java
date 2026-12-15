package io.github.subtrum.mybatisstrict.sample.partition;

import io.github.subtrum.mybatisstrict.mapper.PartitionMapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface OrderMapper extends PartitionMapper<OrderEntity, String> {}
