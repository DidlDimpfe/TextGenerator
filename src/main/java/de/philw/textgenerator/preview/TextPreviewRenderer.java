package de.philw.textgenerator.preview;

import de.philw.textgenerator.utils.Direction;
import org.bukkit.Location;

import java.util.List;

/**
 * Renders a non-destructive preview of a text before it is materialized into real world blocks.
 */
public interface TextPreviewRenderer {

    void update(Location topLeft, Direction direction, String[][] blocks,
                List<GreedyMesher.MeshRect> rects, boolean validPosition);

    void clear();

    boolean isActive();
}
