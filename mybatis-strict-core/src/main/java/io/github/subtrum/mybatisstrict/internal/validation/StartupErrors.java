package io.github.subtrum.mybatisstrict.internal.validation;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.util.ArrayList;
import java.util.List;

/** Collects independent startup failures without hiding the original errors. */
public final class StartupErrors {
    private final List<String> messages = new ArrayList<>();
    private final List<RuntimeException> failures = new ArrayList<>();

    public boolean check(String context, Runnable check) {
        try {
            check.run();
            return true;
        } catch (RuntimeException error) {
            fail(context, error);
            return false;
        }
    }

    public void fail(String context, RuntimeException error) {
        messages.add(context + ": " + error.getMessage());
        failures.add(error);
    }

    public void throwIfAny() {
        if (messages.isEmpty()) {
            return;
        }
        String details = String.join("\n- ", messages);
        var error =
                StrictErrorCode.MS_B_0001.illegalArgument("mybatis-strict startup validation failed:\n- " + details);
        failures.forEach(error::addSuppressed);
        throw error;
    }
}
