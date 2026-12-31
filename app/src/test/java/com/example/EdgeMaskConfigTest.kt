package com.example

import com.example.model.BlurOverlayConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeMaskConfigTest {

    @Test
    fun `default BlurOverlayConfig keeps top and bottom edge masks off with solid black default`() {
        val cfg = BlurOverlayConfig()
        assertFalse(cfg.topMaskEnabled)
        assertFalse(cfg.bottomMaskEnabled)
        assertFalse(cfg.hasAnyEdgeMask)
        assertTrue(cfg.edgeMaskSolidBlack)
        assertEquals(0f, cfg.effectiveShaderTopMaskHeight(), 0.0001f)
        assertEquals(0f, cfg.effectiveShaderBottomMaskHeight(), 0.0001f)
        assertEquals(BlurOverlayConfig.DEFAULT_EDGE_MASK_HEIGHT, cfg.clampedTopMaskHeight(), 0.0001f)
        assertEquals(BlurOverlayConfig.DEFAULT_EDGE_MASK_HEIGHT, cfg.clampedBottomMaskHeight(), 0.0001f)
    }

    @Test
    fun `edge mask heights clamp safely to 4 to 28 percent and zero out when disabled`() {
        val overSized = BlurOverlayConfig(
            topMaskEnabled = true,
            topMaskHeightFraction = 0.75f,
            bottomMaskEnabled = true,
            bottomMaskHeightFraction = -0.20f,
            edgeMaskSolidBlack = false
        )
        assertTrue(overSized.hasAnyEdgeMask)
        assertEquals(BlurOverlayConfig.EDGE_MASK_MAX_HEIGHT, overSized.effectiveShaderTopMaskHeight(), 0.0001f)
        assertEquals(BlurOverlayConfig.EDGE_MASK_MIN_HEIGHT, overSized.effectiveShaderBottomMaskHeight(), 0.0001f)
        assertFalse(overSized.edgeMaskSolidBlack)

        val topOnly = overSized.copy(bottomMaskEnabled = false)
        assertTrue(topOnly.hasAnyEdgeMask)
        assertEquals(BlurOverlayConfig.EDGE_MASK_MAX_HEIGHT, topOnly.effectiveShaderTopMaskHeight(), 0.0001f)
        assertEquals(0f, topOnly.effectiveShaderBottomMaskHeight(), 0.0001f)
    }

    @Test
    fun `clampEdgeMaskHeight preserves valid in-range values`() {
        assertEquals(0.10f, BlurOverlayConfig.clampEdgeMaskHeight(0.10f), 0.0001f)
        assertEquals(0.14f, BlurOverlayConfig.clampEdgeMaskHeight(0.14f), 0.0001f)
        assertEquals(0.28f, BlurOverlayConfig.clampEdgeMaskHeight(0.28f), 0.0001f)
        assertEquals(0.04f, BlurOverlayConfig.clampEdgeMaskHeight(0.01f), 0.0001f)
        assertEquals(0.28f, BlurOverlayConfig.clampEdgeMaskHeight(0.99f), 0.0001f)
    }
}
