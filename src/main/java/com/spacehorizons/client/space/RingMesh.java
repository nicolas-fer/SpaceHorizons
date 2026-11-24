package com.spacehorizons.client.space;

import java.nio.ByteBuffer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

public final class RingMesh {
    public static final double INNER_RATIO = 1.24;
    public static final double OUTER_RATIO = 2.27;
    public static final int SEGMENTS = 128;

    private final GpuBuffer vertices;
    private final GpuBuffer indices;
    private final int indexCount;

    private RingMesh(GpuBuffer vertices, GpuBuffer indices, int indexCount) {
        this.vertices = vertices;
        this.indices = indices;
        this.indexCount = indexCount;
    }

    public static RingMesh create(double planetRadius) {
        double inner = planetRadius * INNER_RATIO;
        double outer = planetRadius * OUTER_RATIO;
        int vertexCount = (SEGMENTS + 1) * 2;
        int indexCount = SEGMENTS * 6;

        ByteBufferBuilder vAlloc = new ByteBufferBuilder(vertexCount * DefaultVertexFormat.POSITION_COLOR.getVertexSize());
        BufferBuilder vb = new BufferBuilder(vAlloc, PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= SEGMENTS; i++) {
            double angle = (2.0 * Math.PI * i) / SEGMENTS;
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            vb.addVertex((float) (inner * cos), 0.0F, (float) (inner * sin)).setColor(0xFFFFFFFF);
            vb.addVertex((float) (outer * cos), 0.0F, (float) (outer * sin)).setColor(0xFFFFFFFF);
        }
        MeshData built = vb.buildOrThrow();
        GpuBuffer vBuf = RenderSystem.getDevice().createBuffer(() -> "SpaceHorizons saturn ring vertices",
                GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, built.vertexBuffer());
        built.close();
        vAlloc.close();

        ByteBuffer iData = ByteBuffer.allocateDirect(indexCount * Integer.BYTES).order(java.nio.ByteOrder.nativeOrder());
        for (int i = 0; i < SEGMENTS; i++) {
            int i0 = i * 2;
            int o0 = i0 + 1;
            int i1 = i0 + 2;
            int o1 = i0 + 3;
            iData.putInt(i0).putInt(o0).putInt(i1);
            iData.putInt(i1).putInt(o0).putInt(o1);
        }
        iData.flip();
        GpuBuffer iBuf = RenderSystem.getDevice().createBuffer(() -> "SpaceHorizons saturn ring indices",
                GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST, iData);

        return new RingMesh(vBuf, iBuf, indexCount);
    }

    public GpuBuffer vertices() {
        return vertices;
    }

    public GpuBuffer indices() {
        return indices;
    }

    public int indexCount() {
        return indexCount;
    }

    public void close() {
        vertices.close();
        indices.close();
    }
}
