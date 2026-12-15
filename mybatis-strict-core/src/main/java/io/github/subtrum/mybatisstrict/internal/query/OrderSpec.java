package io.github.subtrum.mybatisstrict.internal.query;

public record OrderSpec(String property, Direction direction) {
    public enum Direction {
        ASC,
        DESC
    }
}
