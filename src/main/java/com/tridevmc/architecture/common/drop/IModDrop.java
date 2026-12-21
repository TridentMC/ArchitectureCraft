package com.tridevmc.architecture.common.drop;

/**
 * A self-contained compatibility module loaded only when its required mod is present,
 * registered with {@link RegisterDrop}.
 */
public interface IModDrop {

    /**
     * Called once when the drop is loaded during mod construction.
     */
    default void onLoad() {
    }

    /**
     * Called on the physical client during common setup, after the client proxy is ready.
     */
    default void onClientSetup() {
    }

}
