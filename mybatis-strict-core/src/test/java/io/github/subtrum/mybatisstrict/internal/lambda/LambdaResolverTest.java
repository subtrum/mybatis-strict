package io.github.subtrum.mybatisstrict.internal.lambda;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.wrapper.Getter;
import org.junit.jupiter.api.Test;

class LambdaResolverTest {
    @Test
    void resolvesGetAndIsJavaBeanGettersAndRejectsInvalidReferences() {
        Getter<Bean, String> nameGetter = Bean::getName;
        Getter<Bean, Boolean> enabledGetter = Bean::isEnabled;
        assertEquals("name", LambdaResolver.property(Bean.class, nameGetter));
        assertEquals("enabled", LambdaResolver.property(Bean.class, enabledGetter));

        var nullErr = assertThrows(IllegalArgumentException.class, () -> LambdaResolver.property(Bean.class, null));
        assertTrue(nullErr.getMessage().startsWith("[MS-Q-0001] "), nullErr.getMessage());

        Getter<Bean, String> arbitraryLambda = b -> b.getName();
        var lambdaErr = assertThrows(
                IllegalArgumentException.class, () -> LambdaResolver.property(Bean.class, arbitraryLambda));
        assertTrue(lambdaErr.getMessage().startsWith("[MS-Q-0001] "), lambdaErr.getMessage());

        Getter<Bean, String> nonGetter = Bean::computeValue;
        var nonGetterErr =
                assertThrows(IllegalArgumentException.class, () -> LambdaResolver.property(Bean.class, nonGetter));
        assertTrue(nonGetterErr.getMessage().startsWith("[MS-Q-0001] "), nonGetterErr.getMessage());

        var wrongOwner = assertThrows(
                IllegalArgumentException.class, () -> LambdaResolver.property(OtherBean.class, nameGetter));
        assertTrue(wrongOwner.getMessage().startsWith("[MS-Q-0001] "), wrongOwner.getMessage());
    }

    static class Bean {
        String getName() {
            return "n";
        }

        boolean isEnabled() {
            return true;
        }

        String computeValue() {
            return "v";
        }
    }

    static class OtherBean {
        String getName() {
            return "o";
        }
    }
}
