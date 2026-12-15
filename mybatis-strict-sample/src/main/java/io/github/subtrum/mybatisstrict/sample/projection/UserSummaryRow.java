package io.github.subtrum.mybatisstrict.sample.projection;

import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public final class UserSummaryRow {
    private String userName;
    private Integer status;

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        UserSummaryRow that = (UserSummaryRow) other;
        return Objects.equals(userName, that.getUserName()) && Objects.equals(status, that.getStatus());
    }

    @Override
    public int hashCode() {
        return Objects.hash(userName, status);
    }

    @Override
    public String toString() {
        return "UserSummaryRow[userName=" + userName + ", status=" + status + "]";
    }
}
