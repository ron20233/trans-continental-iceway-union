package info.tciu.mapoverlay;

import net.minecraft.client.gui.components.EditBox;

import java.util.function.Consumer;

/** A key press or typed character, independent of the Minecraft version. {@code send} passes it to a text box. */
public record Key(boolean escape, boolean enter, Consumer<EditBox> send) {
}
