package info.tciu.mapoverlay.mixin;

import info.tciu.mapoverlay.Canvas;
import info.tciu.mapoverlay.Compat;
import info.tciu.mapoverlay.WorldMapHook;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.map.MapProcessor;
import xaero.map.gui.GuiMap;

@Mixin(value = GuiMap.class, remap = false, priority = 1500)
abstract class GuiMapMixin {
	@Shadow
	private double cameraX;
	@Shadow
	private double cameraZ;
	@Shadow
	private double scale;
	@Shadow
	private double screenScale;
	@Shadow
	private MapProcessor mapProcessor;
	@Unique
	private final WorldMapHook tciu$hook = new WorldMapHook();
	@Unique
	private boolean tciu$drawn;

	/** After the map itself, before Xaero's coordinates and buttons, so the lines never cover them. */
	@Inject(method = "extractRenderState", at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC, ordinal = 0,
			target = "Lxaero/map/common/config/option/WorldMapProfiledConfigOptions;ARROW:Lxaero/lib/common/config/option/BooleanConfigOption;"))
	private void tciu$network(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial, CallbackInfo ci) {
		tciu$draw(Canvas.of(g, mouseX, mouseY, partial));
	}

	/** Used only if the place above moved in a Xaero update. */
	@Inject(method = "extractRenderState", at = @At(value = "INVOKE",
			target = "Lxaero/lib/client/gui/ScreenBase;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"))
	private void tciu$networkFallback(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial, CallbackInfo ci) {
		if (!tciu$drawn) tciu$draw(Canvas.of(g, mouseX, mouseY, partial));
		tciu$drawn = false;
	}

	@Unique
	private void tciu$draw(Canvas g) {
		tciu$drawn = true;
		tciu$hook.drawNetwork(g, mapProcessor.getMapWorld().getCurrentDimensionId(), cameraX, cameraZ,
				screenScale > 0 ? scale / screenScale : scale, g.g().guiWidth(), g.g().guiHeight());
	}

	@Inject(method = "renderPreDropdown", at = @At("TAIL"))
	private void tciu$panel(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial, CallbackInfo ci) {
		tciu$hook.drawPanel(Canvas.of(g, mouseX, mouseY, partial), g.guiWidth(), g.guiHeight());
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void tciu$click(MouseButtonEvent e, boolean twice, CallbackInfoReturnable<Boolean> cir) {
		if (tciu$hook.mouseClicked(e.x(), e.y(), e.button())) cir.setReturnValue(true);
	}

	@Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
	private void tciu$release(MouseButtonEvent e, CallbackInfoReturnable<Boolean> cir) {
		if (tciu$hook.mouseReleased(e.button())) cir.setReturnValue(true);
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
	private void tciu$scroll(double x, double y, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
		if (tciu$hook.mouseScrolled(x, y, dy)) cir.setReturnValue(true);
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void tciu$key(KeyEvent e, CallbackInfoReturnable<Boolean> cir) {
		if (tciu$hook.keyPressed(Compat.key(e))) cir.setReturnValue(true);
	}

	@Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
	private void tciu$char(CharacterEvent e, CallbackInfoReturnable<Boolean> cir) {
		if (tciu$hook.charTyped(Compat.character(e))) cir.setReturnValue(true);
	}
}
