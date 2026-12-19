package com.tridevmc.architecture.common.block;

/**
 * Chunk-local sidecar holding which shape positions currently occlude light.
 * This keeps material-derived lighting traits out of the global block state definition.
 */
public interface IShapeLightChunk {
    boolean architecturecraft$isShapeLightOccluder(long pos);

    /**
     * @return the previous occluding value at the position
     */
    boolean architecturecraft$setShapeLightOccluder(long pos, boolean occludes);
}
