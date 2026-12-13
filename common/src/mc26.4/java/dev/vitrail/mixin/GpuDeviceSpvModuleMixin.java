package dev.vitrail.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import com.mojang.renderpearl.frontend.shaders.SPIRVModule;
import dev.vitrail.render.SamplerReach;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.ByteBuffer;

/**
 * Hands a module just made the samplers its reflection leaves out, as 26.3 did where the module was
 * made by the compiler.
 * <p>
 * The 26.4 half. {@code GlslCompiler.compileToSpv} stopped building the module and hands back the
 * words instead; {@code GpuDevice.createSpvModule} builds it, validating first. So the reach has to
 * be read here rather than at the compile, and it has to be read on the words as they arrive, before
 * anything asks the module for its reflection, which is what {@code SPIRVModuleMixin} then narrows.
 * <p>
 * The debug name is the one the compiler was given, unchanged by this end of the call: 26.4 passes
 * the same string through to {@code createSpvModule}, so what {@link SamplerReach#narrow} recognises
 * as this engine's own is what the compile recognised.
 */
@Mixin(FrontendGpuDevice.class)
public abstract class GpuDeviceSpvModuleMixin {

	@WrapOperation(method = "createSpvModule", require = 1,
			at = @At(value = "NEW",
					target = "com/mojang/renderpearl/frontend/shaders/SPIRVModule"))
	private SPIRVModule vitrail$narrow(String name, ByteBuffer spv, ShaderType type,
			String entryPoint, Operation<SPIRVModule> original) {
		SPIRVModule module = original.call(name, spv, type, entryPoint);
		SamplerReach.narrow(name, spv, module);

		return module;
	}
}
