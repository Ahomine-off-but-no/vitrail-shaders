package dev.vitrail.mixin;

import dev.vitrail.screen.VitrailDebugEntry;

import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Puts {@link VitrailDebugEntry} into the F3 screen's registry, at the end of the class
 * initializer that builds it, which is where Iris registers its own two entries.
 * <p>
 * <strong>The 26.4 half.</strong> This game replaced the private {@code register} helper the two
 * older ones keep with a plain {@code WritableRegistry} handed to {@code bootstrap}, so the entry
 * is written straight into that registry instead of through a shadowed method: there is no
 * signature left to shadow, and nothing to keep in step with it. The key is the one
 * {@link VitrailDebugEntry#ID} names, made as a {@code ResourceKey} because that is what this
 * registry is keyed on.
 * <p>
 * {@code require = 0} against this config's default of one, and what it tolerates is precisely the
 * target going away: RETURN cannot fail to match inside a class initializer that exists, so the
 * only thing left for the guard to catch is the game losing this class or its initializer. What is
 * lost is a line of the F3 overlay, the picture is drawn exactly the same without it, and the
 * absence is plain to whoever opens the screen. Refusing to start the game over a debug entry would
 * cost more than the entry.
 */
@Mixin(DebugScreenEntries.class)
public abstract class DebugScreenEntriesMixin {

	@Inject(method = "bootstrap", at = @At("RETURN"), require = 0)
	private static void vitrail$register(WritableRegistry<DebugScreenEntry> registry, CallbackInfo ci) {
		ResourceKey<DebugScreenEntry> key = ResourceKey.create(
				net.minecraft.client.core.registries.ClientRegistries.DEBUG_SCREEN_ENTRY,
				VitrailDebugEntry.ID);
		registry.register(key, new VitrailDebugEntry(), net.minecraft.core.RegistrationInfo.BUILT_IN);
	}
}
