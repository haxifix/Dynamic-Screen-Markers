package com.dynamicmarkers.ui;

import com.dynamicmarkers.DynamicMarkersPlugin;
import com.dynamicmarkers.ScreenMarker;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.util.Collections;
import java.util.Objects;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;

/** Local, identity-checked moves; never copies or reconstructs a marker. */
final class MarkerDragDrop {
    static final DataFlavor FLAVOR = localFlavor();

    private static DataFlavor localFlavor() {
        try {
            return new DataFlavor(DataFlavor.javaJVMLocalObjectMimeType + ";class=" + Payload.class.getName(),
                "Dynamic screen marker", Payload.class.getClassLoader());
        } catch (ClassNotFoundException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    static final class Payload {
        final DynamicMarkersPlugin plugin;
        final ScreenMarker marker;
        Payload(DynamicMarkersPlugin plugin, ScreenMarker marker) {
            this.plugin = plugin;
            this.marker = marker;
        }
    }

    static Transferable transferable(Payload payload) {
        return new Transferable() {
            @Override public DataFlavor[] getTransferDataFlavors() { return new DataFlavor[]{FLAVOR}; }
            @Override public boolean isDataFlavorSupported(DataFlavor flavor) { return FLAVOR.equals(flavor); }
            @Override public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
                if (!isDataFlavorSupported(flavor)) throw new UnsupportedFlavorException(flavor);
                return payload;
            }
        };
    }

    static boolean canMove(DynamicMarkersPlugin plugin, Payload payload, Long groupId) {
        return payload != null && payload.plugin == plugin && payload.marker != null
            && !plugin.isCreatingScreenMarker() && plugin.getLoadError() == null
            && plugin.find(payload.marker.getId()) == payload.marker
            && (groupId == null || plugin.getGroup(groupId) != null)
            && !Objects.equals(payload.marker.getGroupId(), groupId);
    }

    static boolean move(DynamicMarkersPlugin plugin, Payload payload, Long groupId) {
        if (!canMove(plugin, payload, groupId)) return false;
        plugin.moveMarkers(Collections.singletonList(payload.marker), groupId);
        return true;
    }

    static void installSource(JComponent grip, DynamicMarkersPlugin plugin, ScreenMarker marker) {
        grip.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        grip.setTransferHandler(new TransferHandler() {
            @Override public int getSourceActions(JComponent c) { return MOVE; }
            @Override protected Transferable createTransferable(JComponent c) {
                return plugin.isCreatingScreenMarker() ? null : transferable(new Payload(plugin, marker));
            }
        });
        MouseAdapter gesture = new MouseAdapter() {
            private Point start;
            @Override public void mousePressed(MouseEvent e) {
                start = SwingUtilities.isLeftMouseButton(e) ? e.getPoint() : null;
            }
            @Override public void mouseReleased(MouseEvent e) { start = null; }
            @Override public void mouseDragged(MouseEvent e) {
                if (start != null && (e.getModifiersEx() & MouseEvent.BUTTON1_DOWN_MASK) != 0
                    && start.distance(e.getPoint()) >= 4 && !plugin.isCreatingScreenMarker()) {
                    start = null;
                    grip.getTransferHandler().exportAsDrag(grip, e, TransferHandler.MOVE);
                }
            }
        };
        grip.addMouseListener(gesture);
        grip.addMouseMotionListener(gesture);
    }

    static void installTarget(JComponent target, DynamicMarkersPlugin plugin, Long groupId) {
        target.setTransferHandler(new TransferHandler() {
            private Payload read(TransferSupport support) {
                try {
                    Object value = support.getTransferable().getTransferData(FLAVOR);
                    return value instanceof Payload ? (Payload) value : null;
                } catch (UnsupportedFlavorException | IOException | IllegalStateException ex) {
                    return null;
                }
            }
            @Override public boolean canImport(TransferSupport support) {
                if (!support.isDrop() || !support.isDataFlavorSupported(FLAVOR)
                    || (support.getSourceDropActions() & MOVE) == 0
                    || !canMove(plugin, read(support), groupId)) return false;
                support.setDropAction(MOVE);
                return true;
            }
            @Override public boolean importData(TransferSupport support) {
                return canImport(support) && move(plugin, read(support), groupId);
            }
        });
    }
}
