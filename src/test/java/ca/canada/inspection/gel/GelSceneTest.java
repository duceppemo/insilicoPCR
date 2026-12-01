package ca.canada.inspection.gel;

import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The parts of a gel picture, the same for every way of drawing it. */
class GelSceneTest {

    private static final Color GENE = Color.rgb(31, 119, 180);

    @Test
    void aSceneHoldsTheGelLadderBandsAndLabels() {
        List<String> samples = List.of("s1", "s2");
        GelLayout layout = GelLayout.window(1000, 700, samples);
        List<LaneBand> bands = LaneBand.of(layout, 1, "s1", List.of(new GelBand("s1", "toxA", 312)), 2.0, GelColorMode.BLACK);

        GelScene scene = GelScene.of(layout, samples, bands, band -> GENE, GelScene.LADDER_FONT_SIZE, null, java.util.Map.of());

        assertEquals(layout.width(), scene.width());
        GelScene.Box gel = scene.background().get(1);
        assertEquals(BandPaint.GEL, gel.fill());
        assertEquals(layout.gelLeft(), gel.x());
        // A lane and the white line at its left edge, for the ladder and each sample.
        assertEquals(BandPaint.laneFill(2), scene.background().get(2 + 2 * 2).fill());
        assertEquals(15, scene.ladder().size());
        assertNull(scene.ladder().getFirst().lane());
        assertEquals(GelScene.Anchor.END, scene.ladderLabels().getFirst().anchor());
        assertEquals(layout.gelLeft() - 8, scene.ladderLabels().getFirst().x());

        assertEquals(1, scene.bands().size());
        GelScene.Band band = scene.bands().getFirst();
        assertSame(bands.getFirst(), band.lane());
        assertEquals(GENE, band.color());
        assertTrue(band.title().startsWith("Sample: s1"), band.title());

        assertEquals(List.of("Ladder", "s1", "s2"), scene.laneLabels().stream().map(GelScene.Label::text).toList());
        assertEquals(GelScene.Anchor.SLANTED, scene.laneLabels().getLast().anchor());
        assertEquals(GelScene.LADDER_FONT_SIZE, scene.laneLabels().getLast().fontSize());
        assertNull(scene.border().fill());
        assertEquals(3.0, scene.border().strokeWidth());
    }

    @Test
    void aBandIsAHaloAroundItAndLinesAlongItsEdges() {
        LaneBand.BandRect rect = new LaneBand.BandRect(10, 100, 40, 4);
        GelScene.Band band = new GelScene.Band(null, rect, GENE, 0.5, null);

        List<GelScene.Box> boxes = band.boxes();

        assertEquals(new GelScene.Box(8.5, 98, 43, 8, BandPaint.halo(GENE, 0.5), null, 0), boxes.get(0));
        assertEquals(new GelScene.Box(10, 100, 40, 4, BandPaint.body(GENE, 0.5), null, 0), boxes.get(1));
        assertEquals(100.5, boxes.get(2).y());
        assertEquals(103.25, boxes.get(3).y());
        assertEquals(BandPaint.shadow(GENE, 0.5), boxes.get(3).fill());
    }

    @Test
    void aBandOfOnePrimerAloneIsDrawnHollow() {
        // Its outline, in its colour as it is, and no fill: a third grey could not be told from the two others
        // once drawn, a band being a shade of its colour that changes with its size.
        LaneBand.BandRect rect = new LaneBand.BandRect(10, 100, 40, 4);
        GelScene.Band band = new GelScene.Band(null, rect, GelColors.ONE_PRIMER, 0.5, null);
        assertTrue(band.hollow());

        List<GelScene.Box> boxes = band.boxes();

        // Within the 3 px that bands of one size are drawn apart, and on whole pixels: two lines and a row between.
        assertEquals(new GelScene.Box(10.5, 101.5, 39, 2, null, GelColors.ONE_PRIMER, BandPaint.HOLLOW_STROKE),
                boxes.get(1));
        // Wherever the band lies between two pixels (taller than its place, its lines lay on its neighbours; off
        // the pixels, a line was two pale ones, the grey of a minority product).
        for (double shift : new double[] {0.0, 0.2, 0.45, 0.7, 0.95}) {
            GelScene.Box hollow = new GelScene.Band(null, new LaneBand.BandRect(10.2 + shift, 100 + shift, 40.3, 2.6),
                    GelColors.ONE_PRIMER, 0.5, null).body();
            assertEquals(0.5, hollow.x() - Math.floor(hollow.x()), 1e-9, "x at " + shift);
            assertEquals(0.5, hollow.y() - Math.floor(hollow.y()), 1e-9, "y at " + shift);
            assertEquals(2.0, hollow.height());
            assertEquals(Math.rint(hollow.width()), hollow.width());
            assertTrue(Math.abs(hollow.y() + 1.0 - (100 + shift + 1.3)) <= 1.0, "about the band's middle at " + shift);
        }
        assertEquals(List.of(true, true, true, true), boxes.stream().map(box -> box.fill() == null).toList());
        // The same whatever its strength; any other band is filled, and a black one too.
        assertEquals(boxes.get(1), new GelScene.Band(null, rect, GelColors.ONE_PRIMER, 0.9, null).body());
        assertTrue(!new GelScene.Band(null, rect, GelColors.NOT_DETECTED, 0.5, null).hollow()
                && !new GelScene.Band(null, rect, GENE, 0.5, null).hollow()
                && !new GelScene.Band(null, rect, null, 0.5, null).hollow());

        // The legend shows it as it is drawn.
        java.util.LinkedHashMap<String, List<GelBand>> lanes = new java.util.LinkedHashMap<>();
        lanes.put("a", List.of(GelBand.of(ca.canada.inspection.pcr.TestRows.of("a", "its", 1, 300, 300, "c1", "", "its-F",
                "its-F", 0, 0, 0, 0, '+', null, 0, 0), ca.canada.inspection.pcr.ExpectedSizes.Label.TARGET),
                new GelBand("a", "its", 600, ca.canada.inspection.pcr.ExpectedSizes.Label.UNEXPECTED)));
        GelScene scene = GelPicture.scene(lanes, java.util.Map.of("its", Color.BLUE), GelColorMode.SIZE_CHECK);
        assertEquals(List.of("Size check", "Unexpected size", "One primer alone"),
                scene.legendLabels().stream().map(GelScene.Label::text).toList());
        GelScene.Box swatch = scene.legendBoxes().getLast();
        assertTrue(swatch.fill() == null && GelColors.ONE_PRIMER.equals(swatch.stroke()), swatch.toString());
        assertTrue(scene.legendBoxes().get(1).fill() != null);
        assertEquals(1, scene.bands().stream().filter(GelScene.Band::hollow).count());
        // In the window's legend too.
        javafx.scene.shape.Rectangle inWindow = GelNodes.swatch(GelColors.ONE_PRIMER);
        assertTrue(Color.TRANSPARENT.equals(inWindow.getFill()) && GelColors.ONE_PRIMER.equals(inWindow.getStroke()));
        assertEquals(GENE, GelNodes.swatch(GENE).getFill());
        assertNull(GelNodes.swatch(GENE).getStroke());
        assertEquals(2, scene.bands().size());
    }

    @Test
    void aPictureColouredBySizeCheckHasItsLegend() {
        java.util.LinkedHashMap<String, List<GelBand>> lanes = new java.util.LinkedHashMap<>();
        lanes.put("a", List.of(new GelBand("a", "its", 434, ca.canada.inspection.pcr.ExpectedSizes.Label.TARGET)));
        lanes.put("b", List.of(new GelBand("b", "its", 600, ca.canada.inspection.pcr.ExpectedSizes.Label.UNEXPECTED)));

        GelScene scene = GelPicture.scene(lanes, java.util.Map.of("its", Color.BLUE), GelColorMode.SIZE_CHECK);

        assertEquals(List.of("Size check", "Target size", "Unexpected size"),
                scene.legendLabels().stream().map(GelScene.Label::text).toList());
        assertEquals(Color.web("#d03b3b"), scene.bands().getLast().color());
        assertEquals(List.of(), GelPicture.scene(lanes, java.util.Map.of(), GelColorMode.BLACK).legendLabels());
    }
}
