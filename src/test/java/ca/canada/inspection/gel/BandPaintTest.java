package ca.canada.inspection.gel;

import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BandPaintTest {

    private static final Color GENE = Color.rgb(31, 119, 180);

    @Test
    void lanesAlternateBetweenTwoGreys() {
        assertEquals(Color.rgb(244, 244, 244), BandPaint.laneFill(0));
        assertEquals(Color.rgb(232, 232, 232), BandPaint.laneFill(1));
        assertEquals(Color.rgb(244, 244, 244), BandPaint.laneFill(6));
    }

    @Test
    void bandDecorationsFollowTheIntensityWithCaps() {
        assertEquals(0.11, BandPaint.halo(Color.BLACK, 0.5).getOpacity(), 1e-6);
        assertEquals(0.07, BandPaint.highlight(0.5).getOpacity(), 1e-6);
        assertEquals(0.18, BandPaint.highlight(2.0).getOpacity(), 1e-6);
        assertEquals(0.12, BandPaint.shadow(Color.BLACK, 0.5).getOpacity(), 1e-6);
        assertEquals(0.32, BandPaint.shadow(Color.BLACK, 1.5).getOpacity(), 1e-6);
        assertEquals(Color.WHITE.getRed(), BandPaint.highlight(0.5).getRed(), 1e-6);
        assertEquals(0.0, BandPaint.shadow(Color.BLACK, 0.5).getRed(), 1e-6);
    }

    @Test
    void haloAndShadowAreDarkerShadesOfTheBandColour() {
        assertEquals(GENE.getBrightness() * 0.35, BandPaint.halo(GENE, 0.5).getBrightness(), 1e-4);
        assertEquals(0.11, BandPaint.halo(GENE, 0.5).getOpacity(), 1e-6);
        assertEquals(GENE.getBrightness() * 0.75, BandPaint.body(GENE, 0.5).getBrightness(), 1e-4);
        assertEquals(0.775, BandPaint.body(GENE, 0.5).getOpacity(), 1e-6);
        assertEquals(1.0, BandPaint.body(GENE, 1.0).getOpacity(), 1e-6);
        assertEquals(GENE.getBrightness() * 0.25, BandPaint.shadow(GENE, 0.5).getBrightness(), 1e-4);
        assertEquals(0.12, BandPaint.shadow(GENE, 0.5).getOpacity(), 1e-6);
        assertEquals(0.32, BandPaint.shadow(GENE, 2.0).getOpacity(), 1e-6);
    }

    @Test
    void restingBandIsDarkGreyWithoutOutline() {
        BandPaint.State state = BandPaint.State.of(false, false, false, true, false, GENE, 0.6);
        assertEquals(1.0, state.opacity(), 1e-6);
        assertEquals(BandPaint.body(BandPaint.BAND, 0.6), state.bandFill());
        assertNull(state.stroke());
        assertEquals(BandPaint.halo(BandPaint.BAND, 0.6), state.halo());
    }

    @Test
    void aHollowBandKeepsItsOutlineUntilTheOutlineSaysMore() {
        // In the window as in the picture: no fill, no halo, its outline in its colour.
        BandPaint.State resting = BandPaint.State.of(false, false, false, true, true, GelColors.ONE_PRIMER, 0.6);
        assertEquals(Color.TRANSPARENT, resting.bandFill());
        assertEquals(GelColors.ONE_PRIMER, resting.stroke());
        assertEquals(BandPaint.HOLLOW_STROKE, resting.strokeWidth());
        assertEquals(Color.TRANSPARENT, resting.halo());
        // Selected, pointed at or found, the outline is that state's; the band stays hollow.
        BandPaint.State selected = BandPaint.State.of(false, true, false, true, true, GelColors.ONE_PRIMER, 0.6);
        assertEquals(BandPaint.SELECTED, selected.stroke());
        assertEquals(Color.TRANSPARENT, selected.bandFill());
        assertEquals(BandPaint.HOVER, BandPaint.State.of(true, false, false, true, true, GelColors.ONE_PRIMER, 0.6)
                .stroke());
        assertEquals(BandPaint.SEARCH_MATCH, BandPaint.State.of(false, false, true, true, true, GelColors.ONE_PRIMER,
                0.6).stroke());
        // On a black gel every band is black, and filled.
        BandPaint.State black = BandPaint.State.of(false, false, false, true, false, GelColors.ONE_PRIMER, 0.6);
        assertEquals(BandPaint.body(BandPaint.BAND, 0.6), black.bandFill());
        assertNull(black.stroke());
    }

    @Test
    void colourByGeneUsesTheGeneColour() {
        BandPaint.State state = BandPaint.State.of(false, false, false, true, true, GENE, 0.6);
        assertEquals(BandPaint.body(GENE, 0.6), state.bandFill());
    }

    @Test
    void bandsThatDoNotMatchASearchFade() {
        BandPaint.State state = BandPaint.State.of(false, false, true, false, false, GENE, 0.6);
        assertEquals(0.18, state.opacity(), 1e-6);
        assertNull(state.stroke());
    }

    @Test
    void searchMatchesGetAGreenOutline() {
        BandPaint.State state = BandPaint.State.of(false, false, true, true, false, GENE, 0.6);
        assertEquals(BandPaint.SEARCH_MATCH, state.stroke());
        assertEquals(1.25, state.strokeWidth(), 1e-6);
        assertEquals(Color.rgb(60, 180, 75, 0.20), state.halo());
    }

    @Test
    void hoverGetsABlueOutline() {
        BandPaint.State state = BandPaint.State.of(true, false, true, true, false, GENE, 0.6);
        assertEquals(BandPaint.HOVER, state.stroke());
        assertEquals(1.25, state.strokeWidth(), 1e-6);
        assertEquals(Color.rgb(30, 144, 255, 0.25), state.halo());
    }

    @Test
    void selectionWinsOverHover() {
        BandPaint.State state = BandPaint.State.of(true, true, true, true, false, GENE, 0.6);
        assertEquals(BandPaint.SELECTED, state.stroke());
        assertEquals(2.0, state.strokeWidth(), 1e-6);
        assertEquals(Color.rgb(255, 140, 0, 0.28), state.halo());
    }

    @Test
    void aLaneIsHighlightedFromAllOfItsBands() {
        assertEquals(Color.TRANSPARENT, BandPaint.laneHighlight(false, false));
        assertEquals(Color.rgb(30, 144, 255, 0.10), BandPaint.laneHighlight(true, false));
        assertEquals(Color.rgb(30, 144, 255, 0.18), BandPaint.laneHighlight(false, true));
        // A selected band keeps its lane highlighted while another band of the lane is hovered.
        assertEquals(Color.rgb(30, 144, 255, 0.18), BandPaint.laneHighlight(true, true));
    }
}
