package dev.vitrail.fabric.mixin;

import dev.vitrail.platform.EngineStages;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The head of the level's frame on Fabric, where NeoForge posts its frame graph setup event.
 * <p>
 * The 26.4 half. The level's render lost two of its arguments along with the model view matrix: it
 * reads the camera's rotation off the camera state, and the fog colour off the camera state's fog
 * data, so neither is passed any more. What is left is the allocator, the outline flag, the camera
 * state, the terrain fog buffer and the sky flag - and the rotation handed to the engine is still
 * read off the camera state, which is what NeoForge hands its event on this game.
 */
@Mixin(LevelRenderer.class)
public abstract class FrameGraphMixin {

	@Inject(method = "render", at = @At("HEAD"), require = 1)
	private void vitrail$frameGraphSetup(GraphicsResourceAllocator allocator, boolean renderOutline,
			CameraRenderState cameraState, GpuBufferSlice terrainFog,
			boolean shouldRenderSky, CallbackInfo ci) {
		EngineStages.frameGraphSetup(cameraState.viewRotationMatrix, cameraState.pos);
	}
}
