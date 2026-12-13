package dev.vitrail.mixin.game;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.frontend.shaders.PipelineValidator;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.SpvModule;
import dev.vitrail.Vitrail;
import dev.vitrail.render.BufferBlending;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import org.lwjgl.util.spvc.Spvc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The half of the pipeline check that 26.4 moved out of {@code PipelineBuilder} into
 * {@code PipelineValidator}: the strict reading of a shader's declarations against the bind group
 * the pipeline declares, and the matching of the vertex stage's outputs to the fragment stage's
 * inputs by location.
 * <p>
 * 26.3 had both inside {@code PipelineBuilder.generateBackendCreateInfo}, where
 * {@code PipelineBuilderMixin} still patches the per-stage consistency checks that stayed there.
 * 26.4 split the class: {@code PipelineBuilder} now only builds the create info, and
 * {@code PipelineValidator.validatePipelineCreateInfo} is where a pack is refused. Every refusal
 * this mod has to answer for lives here:
 * <ul>
 *   <li>a storage buffer or storage image, which a pack declares in this engine's layouts as a
 *       uniform buffer and a sampled image respectively, exactly as on 26.2 - the resource type is
 *       read here as the kind the pipeline declares;</li>
 *   <li>a one or three dimensional image, read here as two dimensional, for the reason 26.2 did it:
 *       the refusal is the facade's, and the view bound is the one or three dimensional view the
 *       engine allocated;</li>
 *   <li>and the location matching, which a pack's units cannot satisfy because their compiler
 *       assigns locations in each stage's own declaration order - so the fragment inputs are moved
 *       onto the vertex output of the same name before the validator maps them.</li>
 * </ul>
 * See {@code PipelineBuilderMixin} for the shared rationale of the first two.
 */
@Mixin(PipelineValidator.class)
public abstract class PipelineValidatorMixin {

	/**
	 * The validator compares {@code SpvUtil.resourceType(pipelineUniform.type())} with what the
	 * shader reflects. A pack's storage buffer is declared as a uniform buffer and its storage image
	 * as a sampled image, so the reflected kind is reported as the declared kind. One occurrence:
	 * {@code int definedResourceType = descriptor.resourceType();}.
	 */
	@WrapOperation(method = "validatePipelineCreateInfo", require = 1,
			at = @At(value = "INVOKE",
					target = "Lcom/mojang/renderpearl/api/pipeline/SpvModule$Reflection$Descriptor;"
							+ "resourceType()I"))
	private static int vitrail$declaredKind(SpvModule.Reflection.Descriptor descriptor,
			Operation<Integer> original) {
		int kind = original.call(descriptor);
		if (kind == Spvc.SPVC_RESOURCE_TYPE_STORAGE_BUFFER) {
			return Spvc.SPVC_RESOURCE_TYPE_UNIFORM_BUFFER;
		}

		if (kind == Spvc.SPVC_RESOURCE_TYPE_STORAGE_IMAGE) {
			return Spvc.SPVC_RESOURCE_TYPE_SAMPLED_IMAGE;
		}

		return kind;
	}

	/**
	 * The validator switches on the reflected dimension and throws for {@code SpvDim1D} (0) and
	 * {@code SpvDim3D} (2) outright. Bliss and the packs built on it keep a line of block data as a
	 * one dimensional image ({@code image.imgBlockData}, read as {@code usampler1D}), and without
	 * this every program reading it, their composite1 among them, is refused and the whole pack with
	 * it. {@code SpvDim2D} is 1, which the validator accepts for a sampled image, so one and three
	 * dimensional images are reported as two dimensional. One occurrence:
	 * {@code int definedDimensions = descriptor.type().dimensions();}.
	 */
	@WrapOperation(method = "validatePipelineCreateInfo", require = 1,
			at = @At(value = "INVOKE",
					target = "Lcom/mojang/renderpearl/api/pipeline/SpvModule$Reflection$Type;"
							+ "dimensions()I"))
	private static int vitrail$allowLineAndVolume(SpvModule.Reflection.Type type, Operation<Integer> original) {
		int dimensions = original.call(type);
		return dimensions == 0 || dimensions == 2 ? 1 : dimensions;
	}

	/**
	 * Lets one pipeline carry a different blend function on each colour target it writes, where the
	 * device can really keep them apart.
	 * <p>
	 * 26.3 asked this inside {@code RenderPipeline.Builder.build()}, which compared each target's
	 * blend against the one before it and threw on a difference; 26.4 moved that comparison into the
	 * validator. It is still right to refuse on both of the game's roads: OpenGL sets the blend
	 * function once for the whole draw, and Vulkan fills one
	 * {@code VkPipelineColorBlendAttachmentState} per slot but requires every element to be identical
	 * unless {@code independentBlend} is enabled, which the game asks for nowhere.
	 * <p>
	 * So this is the second half of the permission {@link BufferBlending} describes, the device
	 * feature being the first: {@code VulkanBackendMixin} asks for the feature and answers there
	 * whether it was given, and this lifts the refusal standing in front of it. Every pipeline the
	 * process builds goes through this validator, so the condition is the two together, which is what
	 * {@link BufferBlending#parting()} is.
	 */
	@WrapOperation(method = "validatePipelineCreateInfo", require = 1,
			at = @At(value = "INVOKE",
					target = "Ljava/util/Optional;equals(Ljava/lang/Object;)Z"))
	private static boolean vitrail$blendApart(Optional<?> current, Object last, Operation<Boolean> original) {
		return original.call(current, last) || BufferBlending.parting();
	}

	/**
	 * The outputs of the vertex stage of this engine's pipeline being validated, by name, between
	 * the validator's reading of them and its reading of the fragment stage's inputs, on this
	 * thread.
	 */
	@Unique
	private static final ThreadLocal<Map<String, Integer>> VITRAIL$WRITTEN = new ThreadLocal<>();

	/**
	 * Links the two stages of this engine's pipelines by name, as 26.2's {@code rebind} did.
	 * <p>
	 * The validator matches a fragment input to the vertex output at the same location, and a
	 * pack's units carry no locations: the compiler assigns each stage's in the order that stage
	 * declares them, which a pack is free to make different in the two. So before the validator
	 * reads the fragment stage, every input of it is moved to the location of the vertex output of
	 * the same name, which the module writes into its own SPIR-V. Only this engine's pipelines,
	 * whose shaders are named under its namespace: the game's own declare their locations and are
	 * matched as the game means them.
	 * <p>
	 * Two occurrences, both in {@code validatePipelineCreateInfo}, one for the vertex stage's
	 * outputs and one for the fragment stage's inputs. Note that 26.4 passes the <em>vertex</em>
	 * stage name to both calls, so the namespace test sees the same string either way and the
	 * {@link ShaderType} is what tells the two calls apart.
	 */
	@WrapOperation(method = "validatePipelineCreateInfo", require = 2,
			at = @At(value = "INVOKE",
					target = "Lcom/mojang/renderpearl/frontend/shaders/PipelineValidator;generateSlotMap("
							+ "Ljava/util/List;Ljava/lang/String;"
							+ "Lcom/mojang/renderpearl/api/pipeline/ShaderType;)"
							+ "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;"))
	private static Int2ObjectMap<?> vitrail$linkByName(List<SpvModule.Reflection.InterfaceVariable> variables,
			String stage, ShaderType type, Operation<Int2ObjectMap<?>> original) {
		if (!stage.startsWith(Vitrail.MOD_ID)) {
			return original.call(variables, stage, type);
		}

		if (type == ShaderType.VERTEX) {
			Map<String, Integer> written = new HashMap<>();
			for (SpvModule.Reflection.InterfaceVariable output : variables) {
				written.put(output.name(), output.location());
			}

			VITRAIL$WRITTEN.set(written);
		} else {
			Map<String, Integer> written = VITRAIL$WRITTEN.get();
			VITRAIL$WRITTEN.remove();
			if (written != null) {
				for (SpvModule.Reflection.InterfaceVariable input : variables) {
					Integer location = written.get(input.name());
					if (location != null) {
						input.location(location);
					}
				}
			}
		}

		return original.call(variables, stage, type);
	}
}
