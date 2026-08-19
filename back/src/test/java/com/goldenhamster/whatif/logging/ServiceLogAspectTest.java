package com.goldenhamster.whatif.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goldenhamster.whatif.support.TestTags;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class ServiceLogAspectTest {

    private final ServiceLogAspect aspect = new ServiceLogAspect();

    @Test
    void service_method_실행_결과를_그대로_반환한다() throws Throwable {
        ProceedingJoinPoint joinPoint = mockJoinPoint("createOrder", TestService.class);
        when(joinPoint.proceed()).thenReturn("ok");

        Object result = aspect.logService(joinPoint);

        assertThat(result).isEqualTo("ok");
        verify(joinPoint).proceed();
    }

    private ProceedingJoinPoint mockJoinPoint(String methodName, Class<?> declaringType) {
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        Signature signature = mock(Signature.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getName()).thenReturn(methodName);
        when(signature.getDeclaringType()).thenReturn(declaringType);
        return joinPoint;
    }

    private static class TestService {
    }
}
