/**
 * Mixins that bridge ArchitectureCraft's position-indexed material traits into vanilla lighting,
 * skylight and heightmap code. The sidecar is populated on the main thread and read on lighting
 * worker threads; mixins must only read immutable views or thread-safe sidecar state.
 */
package com.tridevmc.architecture.common.mixin;
