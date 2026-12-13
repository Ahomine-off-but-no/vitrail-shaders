package dev.vitrail.mixin.game;

import dev.vitrail.render.GeometryHold;
import dev.vitrail.render.LevelPass;
import dev.vitrail.render.SkyDraw;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderPassLayouts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Makes the game's sky pass one that can step aside while a pack serves the sky.
 * <p>
 * <strong>The 26.4 half.</strong> {@code SkyRenderer.render} no longer opens its own pass: it is
 * handed one, and the one it is handed is opened by {@code LevelRenderer.addSkyPass} inside the
 * frame pass that method records. So the pass cannot be replaced from the sky renderer at all, and
 * this moves to the opening, which is the same place in the frame - the sky pass is the only pass
 * on {@link RenderPassLayouts#COLOR_ONLY} opened with the label {@code "Sky"} - and the only change
 * is which class holds the hook.
 * <p> * Everything below is the 26.3 twin's: the pass the game opened becomes a {@link LevelPass}, which
 * steps aside whenever something is recorded that a pass may not hold and opens again, without
 * emptying anything, at the game's next call.
 * <p>
 * The opening itself is the four-argument overload, not the six: this pass carries a colour image
 * and no depth, which is what {@code RenderPassLayouts.COLOR_ONLY} says, so there is no depth view to
 * hand {@link LevelPass} and none to leave out of the reopen.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererSkyPassMixin {

	@WrapOperation(method = "lambda$addSkyPass$0", require = 1,
			at = @At(value = "INVOKE",
					target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass("
							+ "Ljava/util/function/Supplier;"
							+ "Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;"
							+ "Lcom/mojang/renderpearl/api/textures/GpuTextureView;"
							+ "Ljava/util/Optional;"
							+ ")Lcom/mojang/renderpearl/api/commands/RenderPass;"))
	private RenderPass vitrail$skyPass(CommandEncoder encoder, Supplier<String> label,
			RenderPassLayout layout, GpuTextureView colour, Optional<?> clearColour,
			Operation<RenderPass> original) {
		RenderPass first = original.call(encoder, label, layout, colour, clearColour);
		if (!SkyDraw.serves()) {
			return first;
		}

		// The sky pass carries no depth image on this game: it is a colour-only pass on the level's
		// own sky target, so the descriptor the pack's pass is built from names a colour and nothing
		// else. Opened again with nothing emptied, which is what the first opening did too.
		return LevelPass.open(first, colour, null, () -> original.call(encoder, label, layout, colour,
				Optional.empty()));
	}
}
