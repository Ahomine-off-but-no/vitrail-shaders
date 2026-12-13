package dev.vitrail.mixin.sodium;

import dev.vitrail.sodium.SodiumPasses;
import dev.vitrail.pack.program.TerrainPass;
import dev.vitrail.render.TerrainDraw;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.caffeinemc.mods.sodium.client.gpu.device.backend.DrawBackend;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ShaderCompilationParameters;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.SodiumTerrainPipelines;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.renderer.oit.OitStage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hands Sodium the pack's own programs in place of its chunk shader, one per pass.
 * <p>
 * <strong>The 26.4 half, against Sodium 0.9.4 for that game.</strong> The hook is no longer on
 * {@code ShaderChunkRenderer.compileProgram}, which 0.9.4 removed: the renderer's {@code begin}
 * folds its arguments into a {@link ShaderCompilationParameters} record and hands it to
 * {@link SodiumTerrainPipelines#compileProgram}, a static method over a static memo. So the program
 * is answered at the head of that static method, which is one point with no state of its own, and
 * short circuiting it there leaves Sodium's memo untouched: nothing of ours is ever handed back once
 * this is turned off.
 * <p>
 * <strong>The pass now arrives in the parameters, and that is better than what it replaces.</strong>
 * The 26.3 shape read the pass and the stage out of {@code SodiumApi}, which the head of the
 * renderer's {@code render} wrote, because a handler capturing no argument served both of
 * {@code compileProgram}'s signatures then. The record carries {@code pass()}, {@code stage()} and
 * {@code vertexType()} itself, so nothing is read off a holder and the answer is for the very
 * parameters being compiled.
 * <p>
 * The three passes are told apart by identity against {@code DefaultTerrainRenderPasses}, and a pass
 * that is none of the three is left to Sodium. That is not defensive: {@code TerrainRenderPass} is a
 * plain class and not an enum, so a mod adding one is a thing the type allows, and drawing it with a
 * program written for another pass would be silently wrong.
 * <p>
 * The vertex format comes from the record's own {@code vertexType}, which is the type {@code begin}
 * built the record from, so it is the format the renderer really binds. A mismatch there would be
 * one nothing reports: an element the shader does not declare shifts the location of every element
 * after it in silence.
 * <p>
 * An order independent stage asks for one of Sodium's own sets, which no pack answers for, and the
 * region offset arrives through push constants, which only the Vulkan backend pushes at all: under
 * OpenGL Sodium sets it as an ordinary uniform and our shader would read nothing.
 * <p>
 * <strong>The memo needs no guard here.</strong> 26.3 keyed the memo by the render pass alone, so a
 * pipeline built for one vertex format could answer for another and the terrain came out as
 * stretched coloured spikes; the answer was to compare the format on the way out. On this game the
 * key is the parameters record, which carries the vertex type, so an entry built for one format
 * cannot answer for another and there is nothing left to refuse.
 */
@Mixin(value = SodiumTerrainPipelines.class, remap = false)
public abstract class MixinShaderChunkRenderer {

	/**
	 * Answers with the pack's own program in place of Sodium's, for the parameters being compiled.
	 */
	@Inject(method = "compileProgram", at = @At("HEAD"), cancellable = true, require = 1)
	private static void vitrail$terrain(ShaderCompilationParameters parameters,
			CallbackInfoReturnable<RenderPipeline> callback) {
		if (DrawBackend.BACKEND == DrawBackend.OPENGL || parameters.stage() != null) {
			return;
		}

		TerrainRenderPass pass = parameters.pass();
		TerrainPass ours = pass == null ? null : SodiumPasses.of(pass);
		if (ours == null) {
			return;
		}

		VertexFormat format = parameters.vertexType().getVertexFormat();
		RenderPipeline pipeline = TerrainDraw.pipeline(ours, format, pass.getAtlas());
		if (pipeline != null) {
			callback.setReturnValue(pipeline);
		}
	}
}
