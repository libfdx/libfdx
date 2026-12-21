package io.github.libfdx.graphics.gl;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.GraphicsContextLostException;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.GraphicsFeature;
import io.github.libfdx.graphics.buffer.Buffer;
import io.github.libfdx.graphics.buffer.BufferDescriptor;
import io.github.libfdx.graphics.internal.ShaderRenderBindings;
import io.github.libfdx.graphics.pass.LoadOp;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.graphics.pass.RenderPassDescriptor;
import io.github.libfdx.graphics.pass.StoreOp;
import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
import io.github.libfdx.graphics.pipeline.RenderTargetLayout;
import io.github.libfdx.graphics.pipeline.state.ColorTargetState;
import io.github.libfdx.graphics.pipeline.state.ColorWriteMask;
import io.github.libfdx.graphics.pipeline.state.CullMode;
import io.github.libfdx.graphics.pipeline.state.FrontFace;
import io.github.libfdx.graphics.pipeline.state.PrimitiveState;
import io.github.libfdx.graphics.pipeline.state.PrimitiveTopology;
import io.github.libfdx.graphics.shader.ShaderProfile;
import io.github.libfdx.graphics.shader.ShaderStage;
import io.github.libfdx.graphics.shader.reflection.ShaderBinding;
import io.github.libfdx.graphics.shader.reflection.ShaderEntryPoint;
import io.github.libfdx.graphics.shader.reflection.ShaderParameter;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterLayout;
import io.github.libfdx.graphics.shader.reflection.ShaderReflection;
import io.github.libfdx.graphics.shader.reflection.ShaderResourceAccess;
import io.github.libfdx.graphics.shader.reflection.ShaderResourceKind;
import io.github.libfdx.graphics.shader.reflection.ShaderResourceUse;
import io.github.libfdx.graphics.shader.reflection.ShaderScalarType;
import io.github.libfdx.graphics.shader.reflection.ShaderStageVisibility;
import io.github.libfdx.graphics.shader.reflection.ShaderTextureDimension;
import io.github.libfdx.graphics.shader.reflection.ShaderTextureSampleType;
import io.github.libfdx.graphics.shader.reflection.ShaderValueType;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import io.github.libfdx.graphics.target.OffscreenTarget;
import io.github.libfdx.graphics.target.RenderPassColorAttachment;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.graphics.texture.TextureDescriptor;
import io.github.libfdx.graphics.texture.TextureFilter;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.texture.TextureMipmapFilter;
import io.github.libfdx.graphics.texture.TextureMipmaps;
import io.github.libfdx.graphics.texture.TextureUsage;
import io.github.libfdx.graphics.vertex.VertexAttribute;
import io.github.libfdx.graphics.vertex.VertexFormat;
import io.github.libfdx.graphics.vertex.VertexLayout;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GLResourceOwnershipTest {
    @Test
    void uniformLocationsIncludeMissingResultsAndRemainOwnedByTheLinkedProgram() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        GLShaderModuleHandle first = shader(attachment, gl, 100);
        GLShaderModuleHandle second = shader(attachment, gl, 200);
        try {
            gl.resetCalls();
            gl.uniformResult = -1;
            assertEquals(-1, first.uniformLocation("missing"));
            assertEquals(-1, first.uniformLocation("missing"));
            assertEquals(1, gl.calls("uniformLocation"));
            gl.uniformResult = 7;
            assertEquals(7, first.uniformLocation("present"));
            assertEquals(7, first.uniformLocation("present"));
            gl.uniformResult = 11;
            assertEquals(11, second.uniformLocation("present"));
            assertEquals(7, first.uniformLocation("present"));
            assertEquals(3, gl.calls("uniformLocation"));
        } finally {
            first.dispose();
            second.dispose();
            attachment.dispose();
        }
    }

    @Test
    void surfaceCompatibilityRetainsLayoutAcrossResize() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        try {
            attachment.beginFrame();
            var first = attachment.currentFrame().compatibility();
            assertSame(first, attachment.currentFrame().compatibility());
            attachment.endFrame();
            attachment.resize(100, 80);
            attachment.beginFrame();
            var resized = attachment.currentFrame().compatibility();
            assertEquals(100, resized.width());
            assertEquals(80, resized.height());
            assertSame(first.targetLayout(), resized.targetLayout());
            attachment.endFrame();
        } finally {
            attachment.dispose();
        }
    }

    @Test
    void initialBufferRangesPreserveOffsetsAndRejectInvalidOrForeignResources() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        GraphicsDevice device = attachment.device();
        Buffer buffer = device.createBuffer(BufferDescriptor.staticVertex("initial", 16));
        ByteBuffer data = ByteBuffer.allocateDirect(12).position(4);
        device.initializeBufferRange(buffer, 8, data);
        assertEquals(8, gl.bufferOffset);
        assertEquals(8, gl.bufferRemaining);
        assertEquals(4, data.position()); assertEquals(12, data.limit());
        int writes = gl.calls("bufferSubData");
        assertThrows(FdxException.class, () -> device.initializeBufferRange(buffer, 12, data));
        assertEquals(writes, gl.calls("bufferSubData"));
        GLGraphicsAttachment other = attachment(new FakeGL(), new FakeSurface());
        assertThrows(FdxException.class, () -> other.device().initializeBufferRange(buffer, 0, data));
        other.dispose();
        buffer.dispose();
        assertThrows(FdxException.class, () -> device.initializeBufferRange(buffer, 0, data));
        attachment.dispose();
    }
    private static final ProviderId PROVIDER_ID = ProviderId.of("gl-test");
    private static final ShaderReflection UNIFORM_REFLECTION = uniformReflection();

    @Test
    void resetQuerySelectsItsOwnContextBeforeInspectingTheDriver() {
        FakeSurface surface = new FakeSurface();
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment first = attachment(gl, surface);
        GLGraphicsAttachment second = attachment(new FakeGL(), new FakeSurface());
        gl.expectedSurface = surface;
        try {
            first.processEvents();
            assertSame(surface, FakeSurface.current);
        } finally { first.dispose(); second.dispose(); }
    }

    @Test
    void bindingLossInvalidatesTheShareGroupWithoutQueryingOrCleaningNativeObjects() {
        FakeSurface surface = new FakeSurface();
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment first = attachment(gl, surface);
        GLGraphicsAttachment shared = new GLGraphicsAttachment(PROVIDER_ID, gl.api(), new FakeSurface(),
                64, 48, TextureFormat.RGBA8_UNORM, first);
        surface.bindingFailure = new GraphicsContextLostException(PROVIDER_ID);
        gl.resetCalls(); gl.lossQueries = 0;
        try {
            assertThrows(GraphicsContextLostException.class, first::processEvents);
            assertTrue(first.resourceDomain().isLost());
            assertThrows(GraphicsContextLostException.class, shared::beginFrame);
            assertEquals(0, gl.lossQueries);
        } finally { first.dispose(); shared.dispose(); }
        assertEquals(0, gl.calls());
    }

    @Test
    void swapLossClosesPreparationImmediatelyAndCannotReviveTheDomain() {
        FakeSurface surface = new FakeSurface();
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, surface);
        attachment.beginFrame();
        surface.swapFailure = new GraphicsContextLostException(PROVIDER_ID);
        assertThrows(GraphicsContextLostException.class, attachment::endFrame);
        try {
            assertTrue(attachment.resourceDomain().isLost());
            assertEquals(1, gl.preparationCloses);
            surface.swapFailure = null;
            assertThrows(GraphicsContextLostException.class, attachment::beginFrame);
        } finally { attachment.dispose(); }
    }

    @Test
    void ordinarySurfaceErrorIsNotReportedAsDeviceLoss() {
        FakeSurface surface = new FakeSurface();
        GLGraphicsAttachment attachment = attachment(new FakeGL(), surface);
        attachment.beginFrame();
        FdxException failure = new FdxException("Surface unavailable");
        surface.swapFailure = failure;
        try {
            assertSame(failure, assertThrows(FdxException.class, attachment::endFrame));
            assertTrue(!attachment.resourceDomain().isLost());
            surface.swapFailure = null;
            assertTrue(attachment.beginFrame()); attachment.endFrame();
        } finally { attachment.dispose(); }
    }

    @Test
    void detectedContextLossRejectsStaleCommandsAndUploadsButCleanupIsSafeAfterNativeRestoration() {
        FakeGL gl=new FakeGL();
        GLGraphicsAttachment attachment=attachment(gl,new FakeSurface());
        var device=attachment.device();
        Buffer buffer=device.createBuffer(BufferDescriptor.vertex("old",16));
        Texture texture=device.createTexture(TextureDescriptor.rgba8RenderTarget("old",8,8));
        var shader=shader(attachment,gl,100);
        var pipeline=pipeline(attachment,gl,shader,1);
        attachment.beginFrame();
        var frame=attachment.currentFrame();
        RenderPass pass=frame.commandEncoder().beginRenderPass(RenderPassDescriptor.color(texture.view(),LoadOp.load(),StoreOp.store()));
        gl.lost=true; gl.resetCalls();
        var lost=assertThrows(GraphicsContextLostException.class,attachment::processEvents);
        assertEquals(PROVIDER_ID,lost.providerId());
        assertThrows(GraphicsContextLostException.class,()->pass.setViewport(0,0,8,8));
        assertThrows(GraphicsContextLostException.class,()->device.writeBuffer(buffer,ByteBuffer.allocate(16)));
        assertThrows(
                GraphicsContextLostException.class,
                () -> device.createTexture(TextureDescriptor.rgba8("new", 1, 1)));
        assertThrows(GraphicsContextLostException.class,attachment::currentFrame);
        gl.lost=false; // Native restoration cannot revive old resource identities.
        assertThrows(GraphicsContextLostException.class,attachment::beginFrame);
        assertThrows(GraphicsContextLostException.class,()->frame.commandEncoder().beginRenderPass(
                RenderPassDescriptor.color(texture.view(),LoadOp.load(),StoreOp.store())));
        pass.end(); buffer.dispose(); texture.dispose(); pipeline.dispose(); shader.dispose(); attachment.dispose();
        attachment.dispose();
        assertTrue(buffer.isDisposed()); assertTrue(texture.isDisposed()); assertTrue(attachment.isDisposed());
        assertEquals(0,gl.calls(),"Cleanup must not delete native names from a restored context");
    }

    @Test
    void lossInvalidatesSharedDomainWhileFreshContextCanRebuildWithDifferentResourceIdentity() {
        FakeGL gl=new FakeGL();
        GLGraphicsAttachment first=attachment(gl,new FakeSurface());
        GLGraphicsAttachment shared=new GLGraphicsAttachment(PROVIDER_ID,gl.api(),new FakeSurface(),64,48,TextureFormat.RGBA8_UNORM,first);
        Texture stale=first.device().createTexture(TextureDescriptor.rgba8("stale",1,1));
        gl.lost=true;
        assertThrows(GraphicsContextLostException.class,first::beginFrame);
        assertThrows(GraphicsContextLostException.class,shared::processEvents);
        FakeGL restored=new FakeGL();
        GLGraphicsAttachment fresh=attachment(restored,new FakeSurface());
        try {
            Texture rebuilt=fresh.device().createTexture(TextureDescriptor.rgba8("rebuilt",1,1));
            fresh.device().writeTexture(rebuilt,ByteBuffer.allocate(4));
            assertTrue(fresh.beginFrame()); fresh.endFrame();
            restored.resetCalls();
            assertThrows(FdxException.class,()->fresh.device().writeTexture(stale,ByteBuffer.allocate(4)));
            assertEquals(0,restored.calls());
            rebuilt.dispose();
        } finally { stale.dispose(); first.dispose(); shared.dispose(); fresh.dispose(); }
    }

    @Test
    void disposalCanDetectLossBeforeTheNextFrameAndRemainsIdempotent() {
        FakeGL gl=new FakeGL(); GLGraphicsAttachment attachment=attachment(gl,new FakeSurface());
        Buffer buffer=attachment.device().createBuffer(BufferDescriptor.vertex("old",4));
        gl.lost=true; gl.resetCalls();
        buffer.dispose(); buffer.dispose(); attachment.dispose(); attachment.dispose();
        assertEquals(0,gl.calls());
    }

    @Test
    void halfFloatUploadsPassFormatAndValidateEightBytesPerTexelBeforeNativeCalls() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        Texture texture =
                attachment
                        .device()
                        .createTexture(
                                TextureDescriptor.rgba8("HDR", 3, 2)
                                        .format(TextureFormat.RGBA16_FLOAT));
        ByteBuffer pixels = ByteBuffer.allocateDirect(51);
        pixels.position(3);
        try {
            attachment.device().writeTexture(texture, pixels);
            assertEquals(TextureFormat.RGBA16_FLOAT, gl.uploadFormat);
            assertEquals(48, gl.uploadRemaining);
            assertEquals(3, pixels.position());
            pixels.limit(50);
            gl.resetCalls();
            assertThrows(FdxException.class, () -> attachment.device().writeTexture(texture, pixels));
            assertEquals(0, gl.calls("texSubImage2D"));
            assertEquals(0x881a, GLApi.colorInternalFormat(TextureFormat.RGBA16_FLOAT));
            assertEquals(0x140b, GLApi.colorTransferType(TextureFormat.RGBA16_FLOAT));
        } finally { texture.dispose(); attachment.dispose(); }
    }

    @Test
    void textureBaseInitializationValidatesBeforeAllocationAndKeepsFullChainReplacementStrict() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        var device = attachment.device();
        var descriptor = TextureDescriptor.rgba8RenderTarget("mips", 7, 3).mipLevelCount(3);
        var bytes = ByteBuffer.allocateDirect(90).position(3);
        try {
            assertTrue(device.supportsTextureBaseInitialization());
            assertThrows(FdxException.class, () -> device.createTextureWithBaseLevel(descriptor, bytes.limit(86)));
            assertEquals(0, gl.calls("genTexture"));
            Texture texture = device.createTextureWithBaseLevel(descriptor, bytes.limit(90));
            assertEquals(3, texture.mipLevelCount());
            assertEquals(3, gl.calls("texImage2D"));
            assertEquals(0, gl.calls("texSubImage2D"));
            assertEquals(84, gl.initialBytes);
            assertEquals(3, bytes.position());
            assertEquals(90, bytes.limit());
            assertThrows(FdxException.class, () -> device.writeTexture(texture, bytes));
            texture.dispose();
            var heap = ByteBuffer.allocate(100).position(3).limit(90);
            heap.put(3, (byte) 0x53);
            device.createTextureWithBaseLevel(descriptor, heap).dispose();
            assertEquals(168, gl.initialBytes);
            assertEquals(0x53, gl.initialFirst);
            assertEquals(3, heap.position());
            assertEquals(90, heap.limit());
            gl.resetCalls();
            gl.failOn("texImage2D", 2);
            assertThrows(IllegalStateException.class, () -> device.createTextureWithBaseLevel(descriptor, bytes));
            assertEquals(1, gl.calls("deleteTexture"));
        } finally {
            attachment.dispose();
        }
    }

    @Test
    void mipUploadsValidateAllLevelsAndAttachmentCacheDistinguishesMipLevels() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        Texture texture =
                attachment
                        .device()
                        .createTexture(
                                TextureDescriptor.rgba8RenderTarget("mips", 19, 11)
                                        .mipLevelCount(5));
        try {
            assertEquals(5, gl.calls("texImage2D"));
            assertSame(texture.view(2), texture.view(2));
            assertEquals(4, texture.view(2).width());
            assertEquals(2, texture.view(2).height());
            var levels = TextureMipmaps.rgba8(ByteBuffer.allocate(19*11*4), 19, 11, false, false);
            levels[4].limit(3);
            gl.resetCalls();
            assertThrows(FdxException.class, () -> attachment.device().writeTextureMipLevels(texture, levels));
            assertEquals(0, gl.calls("texSubImage2D"));
            levels[4].limit(4);
            attachment.device().writeTextureMipLevels(texture, levels);
            assertEquals(5, gl.calls("texSubImage2D"));
            assertThrows(FdxException.class, () -> attachment.device().writeTexture(texture, levels[0]));
            assertEquals(5, gl.calls("texSubImage2D"));
            attachment.beginFrame();
            for (int level : new int[] {0, 1, 2, 1, 0}) {
                attachment.currentFrame().commandEncoder().beginRenderPass(new RenderPassDescriptor()
                        .colorAttachment(texture.view(level)).colorLoadOp(LoadOp.clear(0,0,0,1)).colorStoreOp(StoreOp.store())).end();
            }
            assertEquals(3, gl.calls("genFramebuffer"));
            assertEquals(3, gl.calls("framebufferTexture2D"));
            attachment.endFrame();
        } finally { texture.dispose(); attachment.dispose(); }
    }

    @Test
    void pipelineCannotSilentlySelectADifferentLinkedEntryPoint() {
        FakeGL gl=new FakeGL(); GLGraphicsAttachment attachment=attachment(gl,new FakeSurface());
        var shader=shader(attachment,gl,100); gl.resetCalls();
        var error =
                assertThrows(
                        FdxException.class,
                        () ->
                                attachment
                                        .device()
                                        .createRenderPipeline(
                                                RenderPipelineDescriptor.shader(
                                                                shader, TextureFormat.RGBA8_UNORM)
                                                        .fragmentEntryPoint("other")));
        assertTrue(error.getMessage().contains("entry points")); assertEquals(0,gl.calls());
        shader.dispose(); attachment.dispose();
    }

    @Test
    void explicitDepthIsRetainedAcrossPassesAndFramebufferAllocationRollsBack() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl,new FakeSurface());
        var target = new OffscreenTarget(attachment.device(),true);
        target.resize(32,16);
        assertEquals(1,gl.calls("texImageDepth32F"));
        attachment.beginFrame();
        gl.resetCalls();
        target.begin(attachment.currentFrame(),true).end();
        target.begin(attachment.currentFrame(),false).end();
        assertEquals(1,gl.calls("framebufferDepthTexture2D"));
        assertEquals(1,gl.calls("clearDepthBuffer"));
        assertEquals(0,gl.calls("genRenderbuffer"));
        assertEquals(0, gl.calls("discardFramebufferDepth"));
        var transientPass = target.beginDiscardingDepth(attachment.currentFrame());
        assertEquals(0, gl.calls("discardFramebufferDepth"));
        transientPass.end();
        transientPass.end();
        assertEquals(1, gl.calls("discardFramebufferDepth"));
        attachment.endFrame();
        attachment.beginFrame();
        // Reuse all three slots, including the one which previously discarded depth.
        for (int i = 0; i < 3; i++) target.begin(attachment.currentFrame(), true).end();
        assertEquals(1, gl.calls("discardFramebufferDepth"));
        attachment.endFrame();
        target.resize(64,32);
        attachment.beginFrame(); gl.resetCalls(); gl.failOn("framebufferDepthTexture2D",1);
        assertThrows(IllegalStateException.class,()->target.begin(attachment.currentFrame(),true));
        assertEquals(1,gl.calls("genFramebuffer")); assertEquals(1,gl.calls("deleteFramebuffer"));
        attachment.endFrame(); target.dispose(); attachment.dispose();
    }

    @Test
    void colorOnlyFiltersSkipDepthAndCannotReplaceTheImplicitDepthBuffer() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        var target = new OffscreenTarget(attachment.device(), false);
        target.resize(64, 32);
        var color = target.color().view();
        var withDepth = RenderPassDescriptor.color(color, LoadOp.load(), StoreOp.store()).depthClear(1);
        attachment.beginFrame();
        var frame = attachment.currentFrame();
        gl.resetCalls();
        target.begin(frame, true).end();
        assertEquals(0, gl.calls("genRenderbuffer"));
        frame.commandEncoder().beginRenderPass(withDepth).end();
        assertEquals(1, gl.calls("genRenderbuffer"));
        target.begin(frame, false).end();
        frame.commandEncoder().beginRenderPass(withDepth).end();
        assertEquals(2, gl.calls("genFramebuffer"));
        assertEquals(1, gl.calls("renderbufferStorageDepth"));
        assertEquals(1, gl.calls("framebufferRenderbufferDepth"));
        assertEquals(0, gl.calls("discardFramebufferDepth"));
        attachment.endFrame();
        target.dispose();
        attachment.dispose();
        assertEquals(1, gl.calls("deleteRenderbuffer"));
    }

    @Test
    void feedbackSamplingFailsBeforeBindingTheActiveAttachment() {
        FakeGL gl = new FakeGL(); GLGraphicsAttachment attachment = attachment(gl,new FakeSurface());
        var target = new OffscreenTarget(attachment.device(),false);
        target.resize(32,16);
        var shader = shader(attachment,gl,100);
        var pipeline = pipeline(attachment,gl,shader,1);
        attachment.beginFrame(); RenderPass pass = target.begin(attachment.currentFrame(),true);
        pass.setPipeline(pipeline); gl.resetCalls();
        assertThrows(FdxException.class,()->pass.setTexture(0,target.color()));
        assertEquals(0,gl.calls("bindTexture2D"));
        pass.end(); attachment.endFrame(); pipeline.dispose(); shader.dispose(); target.dispose(); attachment.dispose();
    }

    @Test
    void renderPassPoolReusesHighWaterSlotsAndRejectsOverlap() {
        GLGraphicsAttachment attachment = attachment(new FakeGL(), new FakeSurface());
        assertTrue(attachment.beginFrame());
        RenderPassDescriptor descriptor = RenderPassDescriptor.color(
                attachment.currentFrame().colorAttachment(), LoadOp.load(), StoreOp.store());
        RenderPass first = attachment.currentFrame().commandEncoder().beginRenderPass(descriptor);
        assertThrows(FdxException.class,
                () -> attachment.currentFrame().commandEncoder().beginRenderPass(descriptor));
        assertThrows(FdxException.class, attachment::endFrame);
        first.end();
        RenderPass second = attachment.currentFrame().commandEncoder().beginRenderPass(descriptor);
        assertNotSame(first, second);
        second.end();
        attachment.endFrame();

        assertTrue(attachment.beginFrame());
        RenderPass reusedFirst = attachment.currentFrame().commandEncoder().beginRenderPass(descriptor);
        reusedFirst.end();
        RenderPass reusedSecond = attachment.currentFrame().commandEncoder().beginRenderPass(descriptor);
        reusedSecond.end();
        attachment.endFrame();

        assertSame(first, reusedFirst);
        assertSame(second, reusedSecond);
        attachment.dispose();
    }

    @Test
    void independentDeviceRejectsForeignBufferBeforeCallingGl() {
        FakeGL firstGl = new FakeGL();
        FakeGL secondGl = new FakeGL();
        GLGraphicsAttachment first = attachment(firstGl, new FakeSurface());
        GLGraphicsAttachment second = attachment(secondGl, new FakeSurface());
        Buffer buffer = first.device().createBuffer(BufferDescriptor.vertex("first", 16));
        secondGl.resetCalls();

        assertThrows(FdxException.class,
                () -> second.device().writeBuffer(buffer, ByteBuffer.allocateDirect(16)));
        assertEquals(0, secondGl.calls());

        buffer.dispose();
        first.dispose();
        second.dispose();
    }

    @Test
    void deviceRejectsDisposedBufferBeforeCallingGl() {
        FakeGL fakeGl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(fakeGl, new FakeSurface());
        GraphicsDevice device = attachment.device();
        Buffer buffer = device.createBuffer(BufferDescriptor.vertex("disposed", 16));
        buffer.dispose();
        fakeGl.resetCalls();

        assertThrows(FdxException.class,
                () -> device.writeBuffer(buffer, ByteBuffer.allocateDirect(16)));
        assertEquals(0, fakeGl.calls());

        attachment.dispose();
    }

    @Test
    void explicitlySharedDeviceAcceptsBufferFromItsResourceDomain() {
        FakeGL firstGl = new FakeGL();
        FakeGL secondGl = new FakeGL();
        GLGraphicsAttachment first = attachment(firstGl, new FakeSurface());
        GLGraphicsAttachment second = sharedAttachment(secondGl, new FakeSurface(), first);
        Buffer buffer = first.device().createBuffer(BufferDescriptor.vertex("shared", 16));
        secondGl.resetCalls();

        second.device().writeBuffer(buffer, ByteBuffer.allocateDirect(16));
        assertTrue(secondGl.calls() > 0);

        buffer.dispose();
        first.dispose();
        second.dispose();
    }

    @Test
    void beginFrameMakesItsSurfaceCurrentBeforeGlCalls() {
        FakeGL fakeGl = new FakeGL();
        FakeSurface surface = new FakeSurface();
        GLGraphicsAttachment attachment = attachment(fakeGl, surface);
        GLGraphicsAttachment other = attachment(new FakeGL(), new FakeSurface());
        surface.reset();
        fakeGl.resetCalls();

        assertTrue(attachment.beginFrame());
        assertEquals(1, surface.makeCurrentCalls());
        assertTrue(fakeGl.calls() > 0);

        attachment.endFrame();
        attachment.dispose();
        other.dispose();
    }

    @Test
    void deviceRejectsDisposedAndForeignTexturesBeforeCallingGl() {
        FakeGL firstGl = new FakeGL();
        FakeGL secondGl = new FakeGL();
        GLGraphicsAttachment first = attachment(firstGl, new FakeSurface());
        GLGraphicsAttachment second = attachment(secondGl, new FakeSurface());
        Texture foreign = first.device().createTexture(TextureDescriptor.rgba8("foreign", 2, 2));
        secondGl.resetCalls();

        assertThrows(FdxException.class,
                () -> second.device().writeTexture(foreign, ByteBuffer.allocateDirect(16)));
        assertEquals(0, secondGl.calls());

        Texture disposed = second.device().createTexture(TextureDescriptor.rgba8("disposed", 2, 2));
        disposed.dispose();
        secondGl.resetCalls();
        assertThrows(FdxException.class,
                () -> second.device().writeTexture(disposed, ByteBuffer.allocateDirect(16)));
        assertEquals(0, secondGl.calls());

        foreign.dispose();
        first.dispose();
        second.dispose();
    }

    @Test
    void pipelineCreationRejectsDisposedAndForeignShadersBeforeCallingGl() {
        FakeGL firstGl = new FakeGL();
        FakeGL secondGl = new FakeGL();
        GLGraphicsAttachment first = attachment(firstGl, new FakeSurface());
        GLGraphicsAttachment second = attachment(secondGl, new FakeSurface());
        GLShaderModuleHandle foreign = shader(first, firstGl, 101);
        secondGl.resetCalls();

        assertThrows(FdxException.class, () -> second.device().createRenderPipeline(
                RenderPipelineDescriptor.shader(foreign, TextureFormat.RGBA8_UNORM)));
        assertEquals(0, secondGl.calls());

        GLShaderModuleHandle disposed = shader(second, secondGl, 102);
        disposed.dispose();
        secondGl.resetCalls();
        assertThrows(FdxException.class, () -> second.device().createRenderPipeline(
                RenderPipelineDescriptor.shader(disposed, TextureFormat.RGBA8_UNORM)));
        assertEquals(0, secondGl.calls());

        foreign.dispose();
        first.dispose();
        second.dispose();
    }

    @Test
    void renderPassRejectsDisposedAndForeignBindingsBeforeCallingGl() {
        FakeGL firstGl = new FakeGL();
        FakeGL secondGl = new FakeGL();
        GLGraphicsAttachment first = attachment(firstGl, new FakeSurface());
        GLGraphicsAttachment second = attachment(secondGl, new FakeSurface());
        RenderPass pass = beginSurfacePass(first);

        Buffer foreignBuffer = second.device().createBuffer(BufferDescriptor.vertex("foreign", 16));
        firstGl.resetCalls();
        assertThrows(FdxException.class, () -> pass.setVertexBuffer(foreignBuffer));
        assertEquals(0, firstGl.calls());

        Buffer disposedBuffer =
                first.device().createBuffer(BufferDescriptor.vertex("disposed", 16));
        disposedBuffer.dispose();
        firstGl.resetCalls();
        assertThrows(FdxException.class, () -> pass.setVertexBuffer(disposedBuffer));
        assertEquals(0, firstGl.calls());

        GLShaderModuleHandle textureShader = shader(first, firstGl, 200);
        GLRenderPipelineHandle texturePipeline = pipeline(first, firstGl, textureShader, 1);
        pass.setPipeline(texturePipeline);
        Texture foreignTexture =
                second.device().createTexture(TextureDescriptor.rgba8("foreign", 2, 2));
        firstGl.resetCalls();
        assertThrows(FdxException.class, () -> pass.setTexture(0, foreignTexture));
        assertEquals(0, firstGl.calls());

        Texture disposedTexture =
                first.device().createTexture(TextureDescriptor.rgba8("disposed", 2, 2));
        disposedTexture.dispose();
        firstGl.resetCalls();
        assertThrows(FdxException.class, () -> pass.setTexture(0, disposedTexture));
        assertEquals(0, firstGl.calls());

        GLShaderModuleHandle foreignShader = shader(second, secondGl, 201);
        GLRenderPipelineHandle foreignPipeline = pipeline(second, secondGl, foreignShader);
        firstGl.resetCalls();
        assertThrows(FdxException.class, () -> pass.setPipeline(foreignPipeline));
        assertEquals(0, firstGl.calls());

        GLShaderModuleHandle localShader = shader(first, firstGl, 202);
        GLRenderPipelineHandle disposedPipeline = pipeline(first, firstGl, localShader);
        disposedPipeline.dispose();
        firstGl.resetCalls();
        assertThrows(FdxException.class, () -> pass.setPipeline(disposedPipeline));
        assertEquals(0, firstGl.calls());

        pass.end();
        first.endFrame();
        foreignBuffer.dispose();
        foreignTexture.dispose();
        foreignPipeline.dispose();
        foreignShader.dispose();
        texturePipeline.dispose();
        textureShader.dispose();
        localShader.dispose();
        first.dispose();
        second.dispose();
    }

    @Test
    void samplerlessTextureLoadsResolveDistinctStagePrefixedUniforms() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        GLShaderModuleHandle shader = shader(attachment, gl, 250);
        ShaderBinding[] textures = new ShaderBinding[2];
        for (int i = 0; i < textures.length; i++) {
            textures[i] = ShaderBinding.builder(0, i, "image" + i, ShaderResourceKind.SAMPLED_TEXTURE)
                    .visibility(ShaderStageVisibility.FRAGMENT)
                    .access(ShaderResourceAccess.READ)
                    .texture(ShaderTextureDimension.D2, ShaderTextureSampleType.UNKNOWN_FILTERABLE)
                    .build();
        }
        var reflection = ShaderReflection.complete(ShaderProfile.PORTABLE_WEBGPU, new ShaderEntryPoint[]{
                ShaderEntryPoint.builder("vertexMain", ShaderStage.VERTEX).build(),
                ShaderEntryPoint.builder("fragmentMain", ShaderStage.FRAGMENT)
                        .resources(ShaderResourceUse.of(0, 0, 0), ShaderResourceUse.of(0, 1, 0)).build()
        }, textures, new String[0]);
        var pipeline = (GLRenderPipelineHandle) attachment.device().createRenderPipeline(
                RenderPipelineDescriptor.shader(shader, TextureFormat.RGBA8_UNORM).shaderReflection(reflection));
        try {
            for (int i = 0; i < textures.length; i++) {
                var names = Arrays.asList(pipeline.textureUniformNames(i));
                assertTrue(names.contains("f_image" + i));
                assertFalse(names.contains("f_image" + (1 - i)));
            }
        } finally {
            pipeline.dispose();
            shader.dispose();
            attachment.dispose();
        }
    }

    @Test
    void anisotropyIsProbedOnceAndAppliedOnlyToRequestedTextures() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        GraphicsDevice device = attachment.device();
        try {
            assertEquals(8, device.capabilities().limits().maxSamplerAnisotropy());
            var descriptor = TextureDescriptor.rgba8("terrain", 8, 8).mipLevelCount(4)
                    .filters(TextureFilter.LINEAR, TextureFilter.LINEAR, TextureMipmapFilter.LINEAR);
            device.createTexture(descriptor).dispose();
            assertEquals(0, gl.calls("textureAnisotropy2D"));
            device.createTexture(descriptor.maxAnisotropy(4)).dispose();
            assertEquals(4, gl.anisotropy);
            assertEquals(1, gl.calls("textureAnisotropy2D"));
            int allocations = gl.calls("genTexture");
            assertTrue(allocations >= 2);
            assertThrows(FdxException.class, () -> device.createTexture(descriptor.maxAnisotropy(9)));
            assertEquals(allocations, gl.calls("genTexture"));
            assertEquals(1, gl.calls("maxSamplerAnisotropy"));
        } finally {
            attachment.dispose();
        }
    }

    @Test
    void resourceCreationAndUploadsPreserveBindingsAcrossIndexedDraws() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        GraphicsDevice device = attachment.device();
        GLShaderModuleHandle shader = shader(attachment, gl, 251);
        GLRenderPipelineHandle pipeline = pipeline(attachment, gl, shader, 2);
        Texture first = device.createTexture(TextureDescriptor.rgba8("first", 2, 2));
        Texture second = device.createTexture(TextureDescriptor.rgba8("second", 2, 2));
        Buffer indices = device.createBuffer(BufferDescriptor.index("indices", 6));
        RenderPass pass = beginSurfacePass(attachment);
        pass.setPipeline(pipeline);
        pass.setIndexBuffer(indices);
        pass.setTexture(0, first);
        pass.setTexture(1, second);
        int slot0 = gl.textureBindings[0];
        int slot1 = gl.textureBindings[1];
        int index = gl.elementBinding;
        assertTrue(slot0 != 0 && slot1 != 0 && slot0 != slot1 && index != 0);

        Texture other = device.createTexture(TextureDescriptor.rgba8("other", 2, 2));
        Texture mips = device.createTexture(TextureDescriptor.rgba8("mips", 2, 2).mipLevelCount(2));
        Buffer otherIndices = device.createBuffer(BufferDescriptor.index("other", 6));
        assertEquals(slot1, gl.textureBindings[1]);
        assertEquals(index, gl.elementBinding);
        device.writeTexture(other, ByteBuffer.allocate(16));
        device.writeBuffer(otherIndices, ByteBuffer.allocate(6));
        pass.drawIndexed(3, 1, 0, 0, 0);
        assertEquals(slot0, gl.textureBindings[0]);
        assertEquals(slot1, gl.textureBindings[1]);
        assertEquals(index, gl.elementBinding);

        device.writeTextureMipLevels(mips, ByteBuffer.allocate(16), ByteBuffer.allocate(4));
        pass.setTexture(1, second);
        pass.setIndexBuffer(indices);
        pass.drawIndexed(3, 1, 0, 0, 0);
        assertEquals(slot1, gl.textureBindings[1]);
        assertEquals(index, gl.elementBinding);
        pass.end();
        attachment.endFrame();

        device.writeTexture(other, ByteBuffer.allocate(16));
        device.writeBuffer(otherIndices, ByteBuffer.allocate(6));
        assertEquals(0, gl.textureBindings[1]);
        assertEquals(0, gl.elementBinding);
        otherIndices.dispose();
        mips.dispose();
        other.dispose();
        indices.dispose();
        second.dispose();
        first.dispose();
        pipeline.dispose();
        shader.dispose();
        attachment.dispose();
    }

    @Test
    void failedUploadsAndCreationRestoreOnlyLivePassBindings() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        GraphicsDevice device = attachment.device();
        GLShaderModuleHandle shader = shader(attachment, gl, 252);
        GLRenderPipelineHandle pipeline = pipeline(attachment, gl, shader, 1);
        Texture texture = device.createTexture(TextureDescriptor.rgba8("sampled", 2, 2));
        Buffer indices = device.createBuffer(BufferDescriptor.index("indices", 6));
        Texture other = device.createTexture(TextureDescriptor.rgba8("other", 2, 2));
        Buffer otherIndices = device.createBuffer(BufferDescriptor.index("other", 6));
        RenderPass pass = beginSurfacePass(attachment);
        pass.setPipeline(pipeline);
        pass.setTexture(0, texture);
        pass.setIndexBuffer(indices);
        int slot = gl.textureBindings[0];
        int index = gl.elementBinding;

        gl.resetCalls();
        gl.failOn("texImage2D", 1);
        assertThrows(IllegalStateException.class, () -> device.createTexture(TextureDescriptor.rgba8("bad", 2, 2)));
        gl.failOn("elementBufferData", 1);
        assertThrows(IllegalStateException.class, () -> device.createBuffer(BufferDescriptor.index("bad", 6)));
        assertEquals(slot, gl.textureBindings[0]);
        assertEquals(index, gl.elementBinding);
        gl.failOn("texSubImage2D", 1);
        assertThrows(IllegalStateException.class, () -> device.writeTexture(other, ByteBuffer.allocate(16)));
        gl.failOn("elementBufferSubData", 1);
        assertThrows(IllegalStateException.class, () -> device.writeBuffer(otherIndices, ByteBuffer.allocate(6)));
        assertEquals(slot, gl.textureBindings[0]);
        assertEquals(index, gl.elementBinding);

        texture.dispose();
        indices.dispose();
        device.writeTexture(other, ByteBuffer.allocate(16));
        device.writeBuffer(otherIndices, ByteBuffer.allocate(6));
        assertEquals(0, gl.textureBindings[0]);
        assertEquals(0, gl.elementBinding);
        pass.end();
        attachment.endFrame();
        other.dispose();
        otherIndices.dispose();
        pipeline.dispose();
        shader.dispose();
        attachment.dispose();
    }

    @Test
    void rejectsNonPortableStrideOnTheActualPipelineCreationPath() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        GLShaderModuleHandle shader = shader(attachment, gl, 252);
        try {
            var layout = VertexLayout.of(256, VertexAttribute.of(0, VertexFormat.FLOAT32X3, 0));
            var descriptor = RenderPipelineDescriptor.shader(shader, TextureFormat.RGBA8_UNORM)
                    .label("world").vertexLayout(layout);
            gl.resetCalls();
            var error = assertThrows(FdxException.class, () -> attachment.device().createRenderPipeline(descriptor));
            assertTrue(error.getMessage().contains("'world' vertex buffer slot 0 has stride 256 bytes"));
            assertEquals(0, gl.calls());
        } finally {
            shader.dispose();
            attachment.dispose();
        }
    }

    @Test
    void checksEveryFetchBeforeDispatchAndUsesTheInstancedPathForOneRecord() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        GLShaderModuleHandle shader = shader(attachment, gl, 253);
        var position = VertexLayout.of(16, VertexAttribute.of(0, VertexFormat.FLOAT32X3, 0));
        var transform = VertexLayout.instance(24, VertexAttribute.of(1, VertexFormat.FLOAT32X4, 0),
                VertexAttribute.of(2, VertexFormat.FLOAT32X2, 16));
        var pipeline = pipelineWithLayouts(attachment, gl, shader, position, transform);
        var staticPipeline = pipelineWithLayouts(attachment, gl, shader, position);
        // Last vertex has no trailing padding. Six indices can reference just three records.
        Buffer vertices = attachment.device().createBuffer(BufferDescriptor.vertex("vertices", 44));
        Buffer instances = attachment.device().createBuffer(BufferDescriptor.vertex("one identity", 24));
        Buffer indices = attachment.device().createBuffer(BufferDescriptor.index("indices", 12));
        RenderPass pass = beginSurfacePass(attachment);
        pass.setPipeline(pipeline);
        pass.setVertexBuffer(vertices);
        pass.setIndexBuffer(indices);
        assertThrows(FdxException.class, () -> pass.setVertexBuffer(Integer.MAX_VALUE, instances));
        assertThrows(FdxException.class, () -> pass.drawIndexed(6, 1, 0, 0, 0));
        pass.setVertexBuffer(1, instances);
        gl.resetCalls();
        assertThrows(FdxException.class, () -> pass.draw(-1, 1, 0, 0));
        assertThrows(FdxException.class, () -> pass.draw(3, 1, -1, 0));
        assertThrows(FdxException.class, () -> pass.draw(3, 1, 1, 0));
        assertThrows(FdxException.class, () -> pass.draw(3, 1, Integer.MAX_VALUE, 0));
        assertThrows(FdxException.class, () -> pass.drawIndexed(6, 1, 1, 0, 0));
        assertThrows(FdxException.class, () -> pass.drawIndexed(1, 1, Integer.MAX_VALUE, 0, 0));
        assertThrows(FdxException.class, () -> pass.drawIndexed(1, 1, 0, 3, 0));
        assertThrows(FdxException.class, () -> pass.drawIndexed(1, 1, 0, -65536, 0));
        assertThrows(FdxException.class, () -> pass.draw(3, 1, 0, -1));
        var secondInstance = assertThrows(FdxException.class, () -> pass.draw(1, 1, 0, 1));
        assertTrue(secondInstance.getMessage().contains("slot 1 requires 48 bytes"));
        var shortStream = assertThrows(FdxException.class, () -> pass.drawIndexed(6, 2, 0, 0, 0));
        assertTrue(shortStream.getMessage().contains("slot 1 requires 48 bytes"));
        assertEquals(0, gl.calls());

        pass.draw(3, 1, 0, 0);
        pass.drawIndexed(6, 1, 0, 0, 0);
        pass.setPipeline(staticPipeline);
        pass.drawIndexed(3, 1, 3, 0, 0);
        pass.setPipeline(pipeline);
        pass.drawIndexed(3, 1, 3, 0, 0);
        assertEquals(1, gl.calls("drawArraysInstanced"));
        assertEquals(2, gl.calls("drawElementsInstancedBaseVertex"));
        assertEquals(1, gl.calls("drawElementsBaseVertex"));
        instances.dispose();
        assertThrows(FdxException.class, () -> pass.draw(1, 1, 0, 0));
        pass.end();
        vertices.dispose();
        indices.dispose();
        pipeline.dispose();
        staticPipeline.dispose();
        shader.dispose();
    }

    @Test
    void instanceCountControlsBothDrawPathsAndCannotBypassPassLifetime() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        GLShaderModuleHandle shader = shader(attachment, gl, 253);
        GLRenderPipelineHandle pipeline = pipeline(attachment, gl, shader);
        Buffer indices = attachment.device().createBuffer(BufferDescriptor.index("indices", 6));
        RenderPass pass = beginSurfacePass(attachment);
        pass.setPipeline(pipeline);
        pass.setIndexBuffer(indices);
        gl.resetCalls();
        assertThrows(FdxException.class, () -> pass.draw(3, -1, 0, 0));
        assertThrows(FdxException.class, () -> pass.drawIndexed(3, -1, 0, 0, 0));
        pass.draw(3, 0, 0, 0);
        pass.drawIndexed(3, 0, 0, 0, 0);
        assertEquals(0, gl.calls());

        pass.draw(3, 1, 0, 0);
        pass.draw(3, 2, 0, 0);
        pass.drawIndexed(3, 1, 0, 0, 0);
        pass.drawIndexed(3, 2, 0, 0, 0);
        assertEquals(1, gl.calls("drawArrays"));
        assertEquals(1, gl.calls("drawArraysInstanced"));
        assertEquals(1, gl.calls("drawElementsBaseVertex"));
        assertEquals(1, gl.calls("drawElementsInstancedBaseVertex"));
        pass.end();
        assertThrows(FdxException.class, () -> pass.draw(3, 0, 0, 0));
        assertThrows(FdxException.class, () -> pass.drawIndexed(3, 0, 0, 0, 0));
        attachment.endFrame();
        indices.dispose();
        pipeline.dispose();
        shader.dispose();
        attachment.dispose();
    }

    @Test
    void drawRejectsTextureDisposedAfterBindingBeforeCallingGl() {
        FakeGL fakeGl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(fakeGl, new FakeSurface());
        GLShaderModuleHandle shader = shader(attachment, fakeGl, 250);
        GLRenderPipelineHandle pipeline = pipeline(attachment, fakeGl, shader, 1);
        Texture texture =
                attachment.device().createTexture(TextureDescriptor.rgba8("sampled", 2, 2));
        RenderPass pass = beginSurfacePass(attachment);
        pass.setPipeline(pipeline);

        fakeGl.resetCalls();
        assertThrows(FdxException.class, () -> pass.setTexture(-1, texture));
        assertThrows(FdxException.class, () -> pass.setTexture(1, texture));
        assertThrows(FdxException.class, () -> pass.draw(3, 1, 0, 0));
        assertEquals(0, fakeGl.calls());

        pass.setTexture(0, texture);
        texture.dispose();
        fakeGl.resetCalls();
        assertThrows(FdxException.class, () -> pass.draw(3, 1, 0, 0));
        assertEquals(0, fakeGl.calls());

        pass.end();
        attachment.endFrame();
        pipeline.dispose();
        shader.dispose();
        attachment.dispose();
    }

    @Test
    void webStyleMasksFollowThePipelineAndCannotLeakIntoTheNextClear() {
        FakeGL gl = new FakeGL();
        gl.completeState = false;
        var attachment = attachment(gl, new FakeSurface());
        var device = attachment.device();
        assertFalse(device.capabilities().supports(GraphicsFeature.COMPLETE_RENDER_PIPELINE_STATE));
        assertTrue(device.capabilities().supports(GraphicsFeature.COLOR_WRITE_MASK));
        var shader = shader(attachment, gl, 252);
        var format = TextureFormat.RGBA8_UNORM;
        var descriptor = RenderPipelineDescriptor.shader(shader, format);
        var depth = device.createRenderPipeline(descriptor.colorTargets(
                ColorTargetState.of(format, null, ColorWriteMask.NONE)));
        var red = device.createRenderPipeline(descriptor.colorTargets(
                ColorTargetState.of(format, null, ColorWriteMask.RED)));
        var color = device.createRenderPipeline(descriptor.colorTargets(ColorTargetState.opaque(format)));
        RenderPass pass = beginSurfacePass(attachment);
        gl.resetCalls();
        pass.setPipeline(depth);
        pass.setPipeline(depth);
        assertEquals(ColorWriteMask.NONE, gl.writeMask);
        assertEquals(1, gl.calls("colorWriteMask"));
        pass.setPipeline(color);
        assertEquals(ColorWriteMask.ALL, gl.writeMask);
        pass.setPipeline(red);
        assertEquals(ColorWriteMask.RED, gl.writeMask);
        pass.end();
        assertEquals(ColorWriteMask.ALL, gl.writeMask);
        assertEquals(4, gl.calls("colorWriteMask"));
        assertEquals(0, gl.calls("applyPipelineState"));
        attachment.endFrame();
        depth.dispose();
        red.dispose();
        color.dispose();
        shader.dispose();
        attachment.dispose();
    }

    @Test
    void switchingTextureLayoutsClearsBindingsAndUsesOnlyTheActiveSlots() {
        FakeGL gl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(gl, new FakeSurface());
        GLShaderModuleHandle shader = shader(attachment, gl, 250);
        var wide = pipeline(attachment, gl, shader, 2);
        var narrow = pipeline(attachment, gl, shader, 1);
        var empty = pipeline(attachment, gl, shader, 0);
        Texture texture = attachment.device().createTexture(TextureDescriptor.rgba8("sampled", 2, 2));
        RenderPass pass = beginSurfacePass(attachment);
        pass.setPipeline(wide);
        pass.setTexture(0, texture);
        pass.setTexture(1, texture);
        pass.draw(3, 1, 0, 0);

        pass.setPipeline(narrow);
        assertThrows(FdxException.class, () -> pass.setTexture(1, texture));
        assertThrows(FdxException.class, () -> pass.draw(3, 1, 0, 0));
        pass.setTexture(0, texture);
        pass.draw(3, 1, 0, 0);

        pass.setPipeline(empty);
        assertThrows(FdxException.class, () -> pass.setTexture(0, texture));
        pass.draw(3, 1, 0, 0);
        pass.setPipeline(wide);
        pass.setTexture(0, texture);
        assertThrows(FdxException.class, () -> pass.draw(3, 1, 0, 0));
        pass.setTexture(1, texture);
        pass.draw(3, 1, 0, 0);

        pass.end();
        attachment.endFrame();
        texture.dispose();
        empty.dispose();
        narrow.dispose();
        wide.dispose();
        shader.dispose();
        attachment.dispose();
    }

    @Test
    void pipelineSwitchAndPassEndDisableSharedVertexArrayAttributes() {
        FakeGL fakeGl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(fakeGl, new FakeSurface());
        GLShaderModuleHandle shader = shader(attachment, fakeGl, 275);
        GLRenderPipelineHandle widePipeline = pipelineWithLayouts(attachment, fakeGl, shader,
                VertexLayout.of(96,
                        VertexAttribute.of(0, VertexFormat.FLOAT32X2, 0),
                        VertexAttribute.of(1, VertexFormat.FLOAT32X4, 8),
                        VertexAttribute.of(2, VertexFormat.FLOAT32X4, 24),
                        VertexAttribute.of(3, VertexFormat.FLOAT32X4, 40),
                        VertexAttribute.of(4, VertexFormat.FLOAT32X4, 56),
                        VertexAttribute.of(5, VertexFormat.FLOAT32X4, 72)));
        GLRenderPipelineHandle narrowPipeline = pipelineWithLayouts(attachment, fakeGl, shader,
                VertexLayout.of(24,
                        VertexAttribute.of(0, VertexFormat.FLOAT32X2, 0),
                        VertexAttribute.of(1, VertexFormat.FLOAT32X4, 8)));
        Buffer buffer =
                attachment.device().createBuffer(BufferDescriptor.vertex("vertex-state", 96));
        RenderPass pass = beginSurfacePass(attachment);
        pass.setPipeline(widePipeline);
        fakeGl.resetCalls();
        pass.setVertexBuffer(buffer);
        assertEquals(1, fakeGl.calls("bindArrayBuffer"));

        fakeGl.resetCalls();
        pass.setPipeline(narrowPipeline);
        assertEquals(1, fakeGl.calls("bindArrayBuffer"));
        assertEquals(6, fakeGl.calls("disableVertexAttribArray"));

        fakeGl.resetCalls();
        pass.end();
        assertEquals(2, fakeGl.calls("disableVertexAttribArray"));
        attachment.endFrame();

        buffer.dispose();
        narrowPipeline.dispose();
        widePipeline.dispose();
        shader.dispose();
        attachment.dispose();
    }

    @Test
    void passRejectsRenderTargetDisposedAfterBeginBeforeCallingGl() {
        FakeGL fakeGl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(fakeGl, new FakeSurface());
        Texture target =
                attachment
                        .device()
                        .createTexture(TextureDescriptor.rgba8RenderTarget("target", 4, 4));
        assertTrue(attachment.beginFrame());
        RenderPass pass = attachment.currentFrame().commandEncoder().beginRenderPass(RenderPassDescriptor.color(
                target.view(), LoadOp.load(), StoreOp.store()));
        target.dispose();
        fakeGl.resetCalls();

        assertThrows(FdxException.class, () -> pass.setViewport(0, 0, 4, 4));
        assertEquals(0, fakeGl.calls());

        pass.end();
        attachment.endFrame();
        attachment.dispose();
    }

    @Test
    void commandEncoderRejectsAnotherAttachmentsFrameViewBeforeCallingGl() {
        FakeGL firstGl = new FakeGL();
        GLGraphicsAttachment first = attachment(firstGl, new FakeSurface());
        GLGraphicsAttachment second = attachment(new FakeGL(), new FakeSurface());
        assertTrue(first.beginFrame());
        assertTrue(second.beginFrame());
        firstGl.resetCalls();

        RenderPassDescriptor descriptor = RenderPassDescriptor.color(second.currentFrame().colorAttachment(),
                LoadOp.load(), StoreOp.store());
        assertThrows(FdxException.class,
                () -> first.currentFrame().commandEncoder().beginRenderPass(descriptor));
        assertEquals(0, firstGl.calls());

        first.endFrame();
        second.endFrame();
        first.dispose();
        second.dispose();
    }

    @Test
    void sharedRenderTargetUsesOneContextLocalFramebufferPerAttachment() {
        FakeGL firstGl = new FakeGL();
        FakeGL secondGl = new FakeGL();
        GLGraphicsAttachment first = attachment(firstGl, new FakeSurface());
        GLGraphicsAttachment second = sharedAttachment(secondGl, new FakeSurface(), first);
        Texture target =
                first.device()
                        .createTexture(TextureDescriptor.rgba8RenderTarget("shared-target", 4, 4));

        renderTo(first, target);
        renderTo(second, target);
        renderTo(first, target);
        assertEquals(1, firstGl.calls("genFramebuffer"));
        assertEquals(1, secondGl.calls("genFramebuffer"));

        target.dispose();
        assertEquals(1, firstGl.calls("deleteFramebuffer"));
        assertEquals(0, secondGl.calls("deleteFramebuffer"));
        assertTrue(second.beginFrame());
        second.endFrame();
        assertEquals(1, secondGl.calls("deleteFramebuffer"));

        first.dispose();
        second.dispose();
    }

    @Test
    void shaderProgramLivesUntilItsLastPipelineIsDisposed() {
        FakeGL fakeGl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(fakeGl, new FakeSurface());
        GLShaderModuleHandle shader = shader(attachment, fakeGl, 301);
        GLRenderPipelineHandle pipeline = pipeline(attachment, fakeGl, shader);
        fakeGl.resetCalls();

        shader.dispose();
        assertEquals(0, fakeGl.calls("deleteProgram"));
        pipeline.dispose();
        assertEquals(1, fakeGl.calls("deleteProgram"));

        attachment.dispose();
    }

    @Test
    void failedBufferConstructionDeletesGeneratedBuffer() {
        FakeGL fakeGl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(fakeGl, new FakeSurface());
        fakeGl.resetCalls();
        fakeGl.failOn("bufferData", 1);

        assertThrows(IllegalStateException.class,
                () -> attachment.device().createBuffer(BufferDescriptor.vertex("failure", 16)));
        assertEquals(1, fakeGl.calls("genBuffer"));
        assertEquals(1, fakeGl.calls("deleteBuffer"));

        attachment.dispose();
    }

    @Test
    void failedTextureConstructionDeletesGeneratedTexture() {
        FakeGL fakeGl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(fakeGl, new FakeSurface());
        fakeGl.resetCalls();
        fakeGl.failOn("texImage2D", 1);

        assertThrows(IllegalStateException.class,
                () -> attachment.device().createTexture(TextureDescriptor.rgba8("failure", 2, 2)));
        assertEquals(1, fakeGl.calls("genTexture"));
        assertEquals(1, fakeGl.calls("deleteTexture"));

        attachment.dispose();
    }

    @Test
    void failedShaderCompilationDeletesGeneratedShader() {
        FakeGL fakeGl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(fakeGl, new FakeSurface());
        fakeGl.resetCalls();
        fakeGl.failOn("shaderSource", 1);

        assertThrows(IllegalStateException.class, () -> ((GLGraphicsDevice)attachment.device())
                .compileShader(GLShaderType.VERTEX, "void main() {}", "failure"));
        assertEquals(1, fakeGl.calls("createShader"));
        assertEquals(1, fakeGl.calls("deleteShader"));

        attachment.dispose();
    }

    @Test
    void failedProgramLinkDeletesGeneratedProgram() {
        FakeGL fakeGl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(fakeGl, new FakeSurface());
        fakeGl.resetCalls();
        fakeGl.failOn("linkProgram", 1);

        assertThrows(IllegalStateException.class,
                () -> ((GLGraphicsDevice)attachment.device()).linkProgram(11, 12, "failure"));
        assertEquals(1, fakeGl.calls("createProgram"));
        assertEquals(1, fakeGl.calls("deleteProgram"));

        attachment.dispose();
    }

    @Test
    void failedUniformBufferConstructionDeletesGeneratedBuffer() {
        FakeGL fakeGl = new FakeGL();
        GLGraphicsAttachment attachment = attachment(fakeGl, new FakeSurface());
        GLShaderModuleHandle shader = shader(attachment, fakeGl, 401);
        RenderPipelineDescriptor descriptor = RenderPipelineDescriptor
                .shader(shader, TextureFormat.RGBA8_UNORM)
                .shaderReflection(UNIFORM_REFLECTION);
        fakeGl.resetCalls();
        fakeGl.failOn("uniformBufferData", 1);

        assertThrows(IllegalStateException.class,
                () -> attachment.device().createRenderPipeline(descriptor));
        assertEquals(1, fakeGl.calls("genBuffer"));
        assertEquals(1, fakeGl.calls("deleteBuffer"));

        shader.dispose();
        attachment.dispose();
    }

    @Test
    void repeatedDrawsKeepTheIndexedUniformBindingUntilThePipelineChanges() {
        FakeGL gl = new FakeGL();
        var attachment = attachment(gl, new FakeSurface());
        var shader = shader(attachment, gl, 403);
        var descriptor = RenderPipelineDescriptor.shader(shader, TextureFormat.RGBA8_UNORM)
                .shaderReflection(UNIFORM_REFLECTION);
        var first = (GLRenderPipelineHandle) attachment.device().createRenderPipeline(descriptor);
        var second = attachment.device().createRenderPipeline(descriptor);
        var block = ShaderParameterBlock.allocate(first.resourceBindings().uniformBuffer().bufferLayout());
        var pass = beginSurfacePass(attachment);
        try {
            gl.resetCalls();
            pass.setPipeline(first);
            pass.setParameterBlock(0, 0, block);
            pass.draw(3, 1, 0, 0);
            pass.draw(3, 1, 0, 0);
            block.setFloat(block.layout().requireHandle("value"), 3);
            pass.setParameterBlock(0, 0, block);
            pass.draw(3, 1, 0, 0);
            assertEquals(2, gl.calls("uniformBufferSubData"));
            assertEquals(1, gl.calls("bindUniformBufferBase"));
            pass.setPipeline(second);
            pass.setParameterBlock(0, 0, block);
            pass.draw(3, 1, 0, 0);
            assertEquals(2, gl.calls("bindUniformBufferBase"));
        } finally {
            pass.end();
            attachment.endFrame();
            second.dispose();
            first.dispose();
            shader.dispose();
            attachment.dispose();
        }
    }

    @Test
    void uniformUploadReusesOnlyMatchingSuccessfulSnapshotsFromTheOwningContext() {
        FakeGL fake = new FakeGL();
        FakeGL shared = new FakeGL();
        GLGraphicsAttachment attachment = attachment(fake, new FakeSurface());
        GLShaderModuleHandle shader = shader(attachment, fake, 402);
        GLRenderPipelineHandle pipeline = (GLRenderPipelineHandle) attachment.device().createRenderPipeline(
                RenderPipelineDescriptor.shader(shader, TextureFormat.RGBA8_UNORM).shaderReflection(UNIFORM_REFLECTION));
        try {
            ByteBuffer data = ByteBuffer.allocateDirect(20).position(4);
            pipeline.uploadUniformData(fake.api(), data);
            pipeline.uploadUniformData(fake.api(), ByteBuffer.allocateDirect(16));
            assertEquals(1, fake.calls("uniformBufferSubData"));
            assertEquals(4, data.position());
            assertEquals(20, data.limit());

            data.putInt(4, 12);
            fake.failOn("uniformBufferSubData", 2);
            assertThrows(IllegalStateException.class, () -> pipeline.uploadUniformData(fake.api(), data));
            pipeline.uploadUniformData(fake.api(), data);
            pipeline.uploadUniformData(fake.api(), data);
            assertEquals(3, fake.calls("uniformBufferSubData"));

            pipeline.uploadUniformData(shared.api(), ByteBuffer.allocateDirect(16));
            assertEquals(1, shared.calls("uniformBufferSubData"));
            pipeline.uploadUniformData(fake.api(), data);
            assertEquals(4, fake.calls("uniformBufferSubData"));
        } finally {
            pipeline.dispose();
            shader.dispose();
            attachment.dispose();
        }
    }

    @Test
    void pipelineSnapshotsStateBeforeDescriptorIsReused() {
        FakeGL fake = new FakeGL();
        GLGraphicsAttachment attachment = attachment(fake, new FakeSurface());
        GLShaderModuleHandle shader = shader(attachment, fake, 900);
        var primitive = PrimitiveState.of(PrimitiveTopology.TRIANGLE_LIST,
                FrontFace.CLOCKWISE, CullMode.FRONT);
        RenderPipelineDescriptor descriptor = RenderPipelineDescriptor.shader(shader, TextureFormat.RGBA8_UNORM)
                .primitiveState(primitive);
        var pipeline = attachment.device().createRenderPipeline(descriptor);
        descriptor.primitiveState(PrimitiveState.triangles());
        RenderPass pass = beginSurfacePass(attachment);
        pass.setPipeline(pipeline);
        assertSame(primitive, fake.appliedPrimitive);
        pass.end();
        pipeline.dispose();
        shader.dispose();
        attachment.dispose();
    }

    private static GLGraphicsAttachment attachment(FakeGL fakeGl, FakeSurface surface) {
        return new GLGraphicsAttachment(PROVIDER_ID, fakeGl.api(), surface, 64, 64,
                TextureFormat.RGBA8_UNORM);
    }

    @Test
    void multisampleUploadsAreRejectedAndResolveIsRecordedOnlyAtPassEnd() {
        FakeGL fake = new FakeGL();
        GLGraphicsAttachment attachment = attachment(fake, new FakeSurface());
        Texture color = attachment.device().createTexture(new TextureDescriptor().size(8, 8)
                .usage(TextureUsage.RENDER_ATTACHMENT).sampleCount(4));
        Texture resolve = attachment.device().createTexture(new TextureDescriptor().size(8, 8)
                .usage(TextureUsage.RENDER_ATTACHMENT));
        fake.resetCalls();
        assertThrows(FdxException.class, () -> attachment.device().writeTexture(color, ByteBuffer.allocateDirect(256)));
        assertEquals(0, fake.calls());
        assertTrue(attachment.beginFrame());
        RenderPass pass = attachment.currentFrame().commandEncoder().beginRenderPass(new RenderPassDescriptor()
                .colorAttachments(RenderPassColorAttachment.resolve(color.view(), resolve.view(),
                        LoadOp.clear(0, 0, 0, 1), StoreOp.store())).depthEnabled(false));
        assertEquals(0, fake.calls("resolveColorFramebuffer"));
        assertEquals(4, pass.compatibility().targetLayout().sampleCount());
        pass.end();
        assertEquals(1, fake.calls("resolveColorFramebuffer"));
        attachment.endFrame();
        resolve.dispose();
        color.dispose();
        attachment.dispose();
    }

    private static ShaderReflection uniformReflection() {
        ShaderParameterLayout layout = ShaderParameterLayout.of(16, 16,
                ShaderParameter.of("value",
                        ShaderValueType.scalar(ShaderScalarType.F32), 0, 4, 4));
        ShaderBinding uniform = ShaderBinding.builder(0, 0, "uniforms",
                        ShaderResourceKind.UNIFORM_BUFFER)
                .visibility(ShaderStageVisibility.VERTEX)
                .access(ShaderResourceAccess.READ)
                .buffer(16, 4, 16, layout)
                .build();
        return ShaderReflection.complete(ShaderProfile.PORTABLE_WEBGPU,
                new ShaderEntryPoint[] {
                        ShaderEntryPoint.builder("vertexMain", ShaderStage.VERTEX)
                                .resources(ShaderResourceUse.of(0, 0, 16))
                                .build(),
                        ShaderEntryPoint.builder("fragmentMain", ShaderStage.FRAGMENT)
                                .build()
                }, new ShaderBinding[] { uniform }, new String[0]);
    }

    private static GLGraphicsAttachment sharedAttachment(FakeGL fakeGl, FakeSurface surface,
            GLGraphicsAttachment sharedAttachment) {
        return new GLGraphicsAttachment(PROVIDER_ID, fakeGl.api(), surface, 64, 64,
                TextureFormat.RGBA8_UNORM, sharedAttachment);
    }

    private static RenderPass beginSurfacePass(GLGraphicsAttachment attachment) {
        assertTrue(attachment.beginFrame());
        return attachment.currentFrame().commandEncoder().beginRenderPass(RenderPassDescriptor.color(
                attachment.currentFrame().colorAttachment(), LoadOp.load(), StoreOp.store()));
    }

    private static void renderTo(GLGraphicsAttachment attachment, Texture texture) {
        assertTrue(attachment.beginFrame());
        RenderPass pass = attachment.currentFrame().commandEncoder().beginRenderPass(RenderPassDescriptor.color(
                texture.view(), LoadOp.load(), StoreOp.store()));
        pass.end();
        attachment.endFrame();
    }

    private static GLShaderModuleHandle shader(GLGraphicsAttachment attachment, FakeGL fakeGl, int program) {
        return new GLShaderModuleHandle(PROVIDER_ID, fakeGl.api(), attachment.resourceDomain(), program);
    }

    private static GLRenderPipelineHandle pipeline(GLGraphicsAttachment attachment, FakeGL fakeGl,
            GLShaderModuleHandle shader) {
        return pipeline(attachment, fakeGl, shader, 0);
    }

    private static GLRenderPipelineHandle pipeline(GLGraphicsAttachment attachment, FakeGL fakeGl,
            GLShaderModuleHandle shader, int sampledTextureCount) {
        RenderPipelineDescriptor descriptor = RenderPipelineDescriptor
                .shader(shader, TextureFormat.RGBA8_UNORM)
                .sampledTextureCount(sampledTextureCount);
        return new GLRenderPipelineHandle(PROVIDER_ID, fakeGl.api(), attachment.resourceDomain(), shader,
                PrimitiveTopology.TRIANGLE_LIST, new VertexLayout[0], sampledTextureCount,
                false, true, 0, ShaderRenderBindings.from(descriptor),
                RenderTargetLayout.color(TextureFormat.RGBA8_UNORM));
    }

    private static GLRenderPipelineHandle pipelineWithLayouts(GLGraphicsAttachment attachment, FakeGL fakeGl,
            GLShaderModuleHandle shader, VertexLayout... vertexLayouts) {
        RenderPipelineDescriptor descriptor = RenderPipelineDescriptor
                .shader(shader, TextureFormat.RGBA8_UNORM)
                .vertexLayouts(vertexLayouts);
        return new GLRenderPipelineHandle(PROVIDER_ID, fakeGl.api(), attachment.resourceDomain(), shader,
                PrimitiveTopology.TRIANGLE_LIST, vertexLayouts, 0,
                false, true, 0, ShaderRenderBindings.from(descriptor),
                RenderTargetLayout.color(TextureFormat.RGBA8_UNORM));
    }

    private static final class FakeSurface implements GLSurface {
        private static FakeSurface current;
        private int makeCurrentCalls;
        private FdxException bindingFailure, swapFailure;

        @Override
        public void makeCurrent() {
            makeCurrentCalls++;
            if (bindingFailure != null) throw bindingFailure;
            current = this;
        }

        @Override
        public void swapBuffers() {
            if (swapFailure != null) throw swapFailure;
        }

        @Override
        public void releaseCurrent() {
        }

        int makeCurrentCalls() {
            return makeCurrentCalls;
        }

        void reset() {
            makeCurrentCalls = 0;
        }
    }

    private static final class FakeGL implements InvocationHandler {
        private int uniformResult;
        private PrimitiveState appliedPrimitive;
        private boolean completeState = true;
        private int writeMask = ColorWriteMask.ALL;
        private int anisotropy = 1;
        private final GLApi api = (GLApi) Proxy.newProxyInstance(
                GLApi.class.getClassLoader(), new Class<?>[] { GLApi.class }, this);
        private int nextHandle = 1;
        private int activeTexture;
        private final int[] textureBindings = new int[16];
        private int elementBinding;
        private int calls;
        private final Map<String, Integer> callsByMethod = new HashMap<>();
        private String failingMethod;
        private int failingCall;
        private TextureFormat uploadFormat;
        private int uploadRemaining;
        private int initialBytes;
        private int initialFirst;
        private int bufferOffset, bufferRemaining;
        private boolean lost;
        private FakeSurface expectedSurface;
        private int lossQueries, preparationCloses;

        GLApi api() {
            return api;
        }

        int calls() {
            return calls;
        }

        int calls(String methodName) {
            return callsByMethod.getOrDefault(methodName, 0);
        }

        void resetCalls() {
            calls = 0;
            callsByMethod.clear();
        }

        void failOn(String methodName, int call) {
            failingMethod = methodName;
            failingCall = call;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            if (method.getName().equals("supportsCompletePipelineState")) return completeState;
            switch (method.getName()) {
                case "colorWriteMask" -> writeMask = (Integer) args[0];
                case "textureAnisotropy2D" -> anisotropy = (Integer) args[0];
                case "activeTexture" -> activeTexture = (Integer) args[0];
                case "bindTexture2D" -> textureBindings[activeTexture] = (Integer) args[0];
                case "bindElementArrayBuffer" -> elementBinding = (Integer) args[0];
            }
            if (method.getName().equals("bufferSubData") && args.length == 2) {
                bufferOffset = (Integer) args[0]; bufferRemaining = ((ByteBuffer) args[1]).remaining();
            }
            if (method.getName().equals("closeShaderPreparation")) {
                preparationCloses++; return null; }
            if (method.getName().equals("applyPipelineState"))
                appliedPrimitive = (PrimitiveState) args[0];
            if (method.getName().equals("isContextLost")) {
                lossQueries++;
                if (expectedSurface != null) assertSame(expectedSurface, FakeSurface.current);
                return lost;
            }
            if (method.getName().equals("texImage2D") && args.length == 5 && args[4] instanceof ByteBuffer bytes) {
                assertEquals(0, (int) args[1]);
                assertTrue(bytes.isDirect());
                initialFirst = bytes.get(bytes.position()) & 255;
                initialBytes += bytes.remaining();
            }
            if (method.getName().equals("texSubImage2D") && args.length == 5) {
                uploadFormat = (TextureFormat) args[0];
                uploadRemaining = ((ByteBuffer) args[4]).remaining();
            }
            calls++;
            callsByMethod.merge(method.getName(), 1, Integer::sum);
            if (method.getName().equals("maxSamplerAnisotropy")) return 8;
            if (method.getName().equals("uniformLocation")) return uniformResult;
            if (method.getName().equals(failingMethod) && calls(method.getName()) == failingCall) {
                throw new IllegalStateException("Injected GL failure at " + method.getName());
            }
            Class<?> type = method.getReturnType();
            if (type == Integer.TYPE) {
                return nextHandle++;
            }
            if (type == Boolean.TYPE) {
                return true;
            }
            if (type == Long.TYPE) {
                return 0L;
            }
            if (type == Float.TYPE) {
                return 0.0f;
            }
            if (type == Double.TYPE) {
                return 0.0d;
            }
            if (type == Byte.TYPE) {
                return (byte) 0;
            }
            if (type == Short.TYPE) {
                return (short) 0;
            }
            if (type == Character.TYPE) {
                return (char) 0;
            }
            return null;
        }
    }
}
