package com.tridevmc.architecture.common.drop;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an {@link IModDrop} for discovery by {@link ModDrops}.
 * Drops are only loaded when every required mod is present and the side matches.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface RegisterDrop {

    /**
     * The mod id that must be loaded for this drop to be registered.
     *
     * @return the mod id to check for.
     */
    String requiredMod();

    /**
     * Whether this drop must only be loaded on the physical client.
     *
     * @return true if this drop is client-only.
     */
    boolean clientOnly() default false;

}
