package io.github.subtrum.mybatisstrict.sample.partition;

import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbPartitionKey;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@DbTable("strict_order")
public class OrderEntity {
    @DbId
    private Long id;

    @DbPartitionKey
    @DbString(20)
    private String bucket;

    @DbString(value = 200, nullable = true)
    private String note;
}
