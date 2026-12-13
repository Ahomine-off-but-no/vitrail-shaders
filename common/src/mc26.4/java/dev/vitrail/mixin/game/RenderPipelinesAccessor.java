package dev.vitrail.mixin.game;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;

/**
 * <strong>Nothing, on 26.4.</strong> 26.3 kept a private {@code WEATHER_SNIPPET} that this modding
 * layer read to build a depth-writing twin of the weather pipeline, and 26.4 removed it: the weather
 * stopped being a pipeline of its own and became a variant of the particle family
 * ({@code ParticleRenderPipelineVariant.WEATHER}), built by {@code RenderPipelines.particle}, which
 * takes its textures and its descriptors from the particle program and never exposes the snippet it
 * assembled them from.
 * <p>
 * What replaces it is {@link dev.vitrail.render.GamePipelines#weatherDepthWrite()}, which rebuilds
 * the whole pipeline from the public pieces {@code RenderPipelines.particle} itself uses rather than
 * from a snippet; see there. This interface stays declared, and empty, because the two older games
 * still need it and the shared sources name it.
 */
@Mixin(RenderPipelines.class)
public interface RenderPipelinesAccessor {
}
