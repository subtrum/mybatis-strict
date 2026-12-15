package io.github.subtrum.mybatisstrict.tests.support;

import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbPartitionKey;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;

@DbTable("strict_order")
public class OrderEntity {
    @DbId
    private Long id;

    @DbPartitionKey
    @DbString(20)
    private String bucket;

    @DbString(value = 200, nullable = true)
    private String note;

    public Long getId() {
        return id;
    }

    public void setId(Long value) {
        id = value;
    }

    public String getBucket() {
        return bucket;
    }

    public void setBucket(String value) {
        bucket = value;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String value) {
        note = value;
    }
}
