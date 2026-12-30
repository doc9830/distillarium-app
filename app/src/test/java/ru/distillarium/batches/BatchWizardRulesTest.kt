package ru.distillarium.batches

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchWizardRulesTest {
    @Test
    fun sugarWashCalculatesWaterVolumeStrengthAndPlato() {
        val plan = BatchWizardRules.sugarWash(sugarKg = 6.0, hydromodule = 3.5)

        assertEquals(21.0, plan.waterL, 1e-9)
        assertEquals(24.72, plan.totalVolumeL, 1e-9)
        assertEquals(3.6, plan.alcoholL, 1e-9)
        assertEquals(14.563, plan.expectedAbv, 0.01)
        assertEquals(22.22, plan.estimatedPlato, 0.05)
        assertTrue(plan.estimatedGravity in 1.085..1.100)
    }

    @Test
    fun hydromoduleChangesWaterAndStrength() {
        val rich = BatchWizardRules.sugarWash(6.0, 3.0)
        val light = BatchWizardRules.sugarWash(6.0, 4.0)

        assertEquals(18.0, rich.waterL, 1e-9)
        assertEquals(24.0, light.waterL, 1e-9)
        assertTrue(rich.expectedAbv > light.expectedAbv)
        assertTrue(rich.estimatedGravity > light.estimatedGravity)
    }

    @Test
    fun platoAndGravityConvertBothWays() {
        val gravity = BatchWizardRules.gravityFromPlato(22.2)
        assertEquals(1.09, gravity, 0.005)
        assertEquals(22.2, BatchWizardRules.plato(gravity), 0.05)
    }

    @Test
    fun rejectsInvalidInput() {
        assertThrows(IllegalArgumentException::class.java) {
            BatchWizardRules.sugarWash(0.0, 3.5)
        }
        assertThrows(IllegalArgumentException::class.java) {
            BatchWizardRules.sugarWash(6.0, 0.0)
        }
    }
}
