package app.superalarmy.super_alarmy

import app.superalarmy.super_alarmy.bridge.NativeMissionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MissionProgressTest {
    @Test
    fun `five missions advance in order and finish after the fifth`() {
        assertEquals(1, MissionProgress.nextIndex(0, 5))
        assertEquals(2, MissionProgress.nextIndex(1, 5))
        assertEquals(3, MissionProgress.nextIndex(2, 5))
        assertEquals(4, MissionProgress.nextIndex(3, 5))
        assertNull(MissionProgress.nextIndex(4, 5))
    }

    @Test
    fun `single mission completes immediately`() {
        assertNull(MissionProgress.nextIndex(0, 1))
    }

    @Test
    fun `sky fallback requests terminal confirmation without advancing chain`() {
        assertEquals(
            MissionCompletionAction.CONFIRM_SKY_OVERRIDE,
            MissionCompletionPolicy.actionFor(NativeMissionMode.SKY_FALLBACK),
        )
    }

    @Test
    fun `precise place success advances the regular mission chain`() {
        assertEquals(
            MissionCompletionAction.ADVANCE_CHAIN,
            MissionCompletionPolicy.actionFor(NativeMissionMode.PRECISE_PLACE),
        )
    }

    @Test
    fun `reference preview is limited to the precise place mission`() {
        assertEquals(
            true,
            ReferencePreviewPolicy.shouldShow(
                NativeMissionMode.PRECISE_PLACE,
                hasReference = true,
                hasThumbnail = true,
            ),
        )
        assertEquals(
            false,
            ReferencePreviewPolicy.shouldShow(
                NativeMissionMode.SKY_FALLBACK,
                hasReference = true,
                hasThumbnail = true,
            ),
        )
    }
}
