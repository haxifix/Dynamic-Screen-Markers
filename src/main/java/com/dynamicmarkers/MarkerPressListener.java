package com.dynamicmarkers;

import java.awt.event.MouseEvent;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import net.runelite.client.input.MouseAdapter;

/** Observe the actual left-button press; AWT may suppress mouseClicked during movement. */
final class MarkerPressListener extends MouseAdapter {
    private final BooleanSupplier creatingMarker;
    private final BiConsumer<Integer, Integer> onPress;

    MarkerPressListener(BooleanSupplier creatingMarker, BiConsumer<Integer, Integer> onPress) {
        this.creatingMarker = creatingMarker;
        this.onPress = onPress;
    }

    @Override
    public MouseEvent mousePressed(MouseEvent event) {
        if (!event.isConsumed() && !creatingMarker.getAsBoolean() &&
            !event.isAltDown() && SwingUtilities.isLeftMouseButton(event)) {
            // Capture the press location, not the cursor's later release location.
            onPress.accept(event.getX(), event.getY());
        }
        return event; // Do not interfere with the game's actual input.
    }
}
