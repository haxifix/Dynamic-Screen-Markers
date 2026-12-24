package com.dynamicmarkers;

import java.awt.Canvas;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import static org.junit.Assert.*;

public class MarkerPressListenerTest {
    private final Canvas canvas = new Canvas();
    private final AtomicBoolean creating = new AtomicBoolean(false);
    private final List<Point> presses = new ArrayList<>();
    private final MarkerPressListener listener = new MarkerPressListener(
        creating::get, (x, y) -> presses.add(new Point(x, y)));

    private MouseEvent event(int type, int modifiers, int x, int y, int button) {
        return new MouseEvent(canvas, type, 100L, modifiers, x, y, 1, false, button);
    }

    @Test public void movingInsideMarkerStillTriggersOnceWithoutMouseClicked() {
        Rectangle marker = new Rectangle(10, 10, 30, 30);
        MouseEvent press = event(MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON1_DOWN_MASK, 15, 16, MouseEvent.BUTTON1);
        assertSame(press, listener.mousePressed(press));
        assertFalse(press.isConsumed());
        listener.mouseDragged(event(MouseEvent.MOUSE_DRAGGED, InputEvent.BUTTON1_DOWN_MASK, 27, 29, MouseEvent.NOBUTTON));
        listener.mouseReleased(event(MouseEvent.MOUSE_RELEASED, 0, 30, 31, MouseEvent.BUTTON1));
        // AWT need not send mouseClicked after a drag.
        assertEquals(1, presses.size());
        assertEquals(new Point(15, 16), presses.get(0));
        assertTrue(marker.contains(presses.get(0)));
    }

    @Test public void stationaryClickDoesNotDoubleFire() {
        listener.mousePressed(event(MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON1_DOWN_MASK, 20, 20, MouseEvent.BUTTON1));
        listener.mouseReleased(event(MouseEvent.MOUSE_RELEASED, 0, 20, 20, MouseEvent.BUTTON1));
        listener.mouseClicked(event(MouseEvent.MOUSE_CLICKED, 0, 20, 20, MouseEvent.BUTTON1));
        assertEquals(1, presses.size());
    }

    @Test public void draggingIntoMarkerDoesNotChangeThePressLocation() {
        Rectangle marker = new Rectangle(10, 10, 30, 30);
        listener.mousePressed(event(MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON1_DOWN_MASK, 4, 5, MouseEvent.BUTTON1));
        listener.mouseDragged(event(MouseEvent.MOUSE_DRAGGED, InputEvent.BUTTON1_DOWN_MASK, 20, 20, MouseEvent.NOBUTTON));
        listener.mouseReleased(event(MouseEvent.MOUSE_RELEASED, 0, 20, 20, MouseEvent.BUTTON1));
        assertEquals(1, presses.size());
        assertFalse(marker.contains(presses.get(0)));
    }

    @Test public void ignoredPressesAndPointerMovementDoNotActivateRules() {
        listener.mouseMoved(event(MouseEvent.MOUSE_MOVED, 0, 20, 20, MouseEvent.NOBUTTON));
        listener.mousePressed(event(MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON3_DOWN_MASK, 20, 20, MouseEvent.BUTTON3));
        listener.mousePressed(event(MouseEvent.MOUSE_PRESSED, InputEvent.ALT_DOWN_MASK | InputEvent.BUTTON1_DOWN_MASK, 20, 20, MouseEvent.BUTTON1));
        MouseEvent consumed = event(MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON1_DOWN_MASK, 20, 20, MouseEvent.BUTTON1);
        consumed.consume();
        listener.mousePressed(consumed);
        creating.set(true);
        listener.mousePressed(event(MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON1_DOWN_MASK, 20, 20, MouseEvent.BUTTON1));
        assertTrue(presses.isEmpty());
    }

    @Test public void repeatedPhysicalPressesAreSeparateActivations() {
        listener.mousePressed(event(MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON1_DOWN_MASK, 20, 20, MouseEvent.BUTTON1));
        listener.mouseReleased(event(MouseEvent.MOUSE_RELEASED, 0, 20, 20, MouseEvent.BUTTON1));
        listener.mousePressed(event(MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON1_DOWN_MASK, 22, 22, MouseEvent.BUTTON1));
        assertEquals(2, presses.size());
    }
}
