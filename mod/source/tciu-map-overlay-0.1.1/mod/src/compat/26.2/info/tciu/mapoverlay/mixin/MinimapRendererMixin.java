package info.tciu.mapoverlay.mixin;

import info.tciu.mapoverlay.Canvas;
import info.tciu.mapoverlay.MinimapHook;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.common.minimap.render.MinimapRenderer;
import xaero.hud.minimap.module.MinimapSession;

@Mixin(value = MinimapRenderer.class, remap = false)
abstract class MinimapRendererMixin {
	/** Runs right after the minimap image, before its coordinates and other text. */
	@Inject(method = "renderOutsidePip", at = @At("HEAD"))
	private void tciu$network(MinimapSession session, int x, int y, int w, int h, double screenScale, float minimapScale, int configured,
			float partial, GuiGraphicsExtractor g, CallbackInfo ci) {
		MinimapHook.draw(Canvas.of(g, -1, -1, partial), session, x, y, screenScale, minimapScale);
	}
}
