/**
 * Mixins that bridge ArchitectureCraft's position-indexed material traits into vanilla lighting,
 * skylight and heightmap code.
 *
 * <p>These exist because NeoForge's lighting pipeline is slow for ArchitectureCraft's shapes and can
 * still fail to light them correctly. Material-dependent light occlusion and heightmap behavior
 * cannot be expressed through block states without multiplying the state count for every shape,
 * and the engine only queries those properties from a state with no position context. A chunk-local
 * sidecar indexed by position is the practical way to give the engine the actual material traits
 * without growing shape state definitions; these mixins are the narrowest hooks that feed those
 * traits into vanilla lighting and heightmap loops.
 *
 * <p>The sidecar is populated on the main thread and read on lighting worker threads. Mixins must
 * only read immutable views or thread-safe sidecar state. Injected members use the
 * `architecturecraft$` prefix so they cannot collide with vanilla members or other mods' mixins.
 */
package com.tridevmc.architecture.common.mixin;
