package com.goldenhamster.whatif.idempotency;

import com.goldenhamster.whatif.entity.IdempotencyOperation;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Idempotent {

    IdempotencyOperation operation();
}
