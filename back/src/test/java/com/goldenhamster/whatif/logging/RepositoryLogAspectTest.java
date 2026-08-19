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
class RepositoryLogAspectTest {

    private final RepositoryLogAspect aspect = new RepositoryLogAspect();

    @Test
    void repository_method_실행_결과를_그대로_반환한다() throws Throwable {
        ProceedingJoinPoint joinPoint = mockJoinPoint("findById", TestRepository.class);
        when(joinPoint.proceed()).thenReturn(1L);

        Object result = aspect.logRepository(joinPoint);

        assertThat(result).isEqualTo(1L);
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

    private interface TestRepository {
    }
}
