package app.superalarmy.super_alarmy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Frontière du cycle de réveil.
 *
 * C'est elle qui décide si la protection contre la désinstallation peut être
 * retirée : se tromper d'un côté laisserait désinstaller pendant une sonnerie,
 * de l'autre retiendrait l'application prisonnière après un réveil accompli.
 */
class AlarmCycleTest {
    private val now = 1_700_000_000_000L

    @Test
    fun `une sonnerie en cours engage le cycle`() {
        assertTrue(AlarmCycle.engaged(sessionActive = true, snoozeUntilMs = 0L, nowMs = now))
    }

    @Test
    fun `le silence d un report engage encore le cycle`() {
        // L'alarme s'est tue, elle revient dans cinq minutes : rien n'est
        // accompli, et c'est exactement le moment ou l'on serait tente de
        // desinstaller.
        assertTrue(
            AlarmCycle.engaged(
                sessionActive = false,
                snoozeUntilMs = now + 5 * 60_000L,
                nowMs = now,
            ),
        )
    }

    @Test
    fun `un report echu ne retient plus rien`() {
        // Soit la sonnerie a repris — `sessionActive` en repond — soit le
        // reveil est clos.
        assertFalse(
            AlarmCycle.engaged(
                sessionActive = false,
                snoozeUntilMs = now - 1L,
                nowMs = now,
            ),
        )
    }

    @Test
    fun `sans reveil ni report le cycle est libre`() {
        assertFalse(AlarmCycle.engaged(sessionActive = false, snoozeUntilMs = 0L, nowMs = now))
        assertNull(AlarmCycle.describe(sessionActive = false, snoozeUntilMs = 0L, nowMs = now))
    }

    @Test
    fun `le message nomme ce qui retient le cycle`() {
        assertEquals(
            "Une sonnerie est en cours.",
            AlarmCycle.describe(sessionActive = true, snoozeUntilMs = 0L, nowMs = now),
        )
        assertEquals(
            "Un report est en attente : la sonnerie revient dans 5 minutes.",
            AlarmCycle.describe(
                sessionActive = false,
                snoozeUntilMs = now + 5 * 60_000L,
                nowMs = now,
            ),
        )
    }

    @Test
    fun `un report imminent ne s annonce pas en zero minute`() {
        // Arrondir vers le bas afficherait « revient dans 0 minutes ».
        assertEquals(
            "Un report est en attente : la sonnerie revient dans moins d'une minute.",
            AlarmCycle.describe(
                sessionActive = false,
                snoozeUntilMs = now + 20_000L,
                nowMs = now,
            ),
        )
    }
}
