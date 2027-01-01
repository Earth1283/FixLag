package io.github.Earth1283.fixLag.listeners

import io.github.Earth1283.fixLag.TestFixture
import org.bukkit.event.inventory.InventoryMoveItemEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.inventory.Inventory
import org.junit.jupiter.api.Test
import org.mockito.Mockito.*
import kotlin.test.*

class HopperOptimizerTest : TestFixture() {
    private fun registeredCount(): Int =
        InventoryMoveItemEvent.getHandlerList().registeredListeners.size

    @Test
    fun `registers only while throttling and unregisters on recovery or disable`() {
        configure("hopper-optimizer.enabled", true)
        configure("hopper-optimizer.tps-threshold", 16.0)
        configure("hopper-optimizer.recover-tps-threshold", 17.0)
        configure("hopper-optimizer.cancel-chance", 1.0)

        val optimizer = HopperOptimizer(featurePlugin)
        val initialListeners = registeredCount()

        optimizer.updateThrottling(20.0)
        assertFalse(optimizer.isThrottling)
        assertEquals(initialListeners, registeredCount())

        optimizer.updateThrottling(15.0)
        assertTrue(optimizer.isThrottling)
        assertEquals(initialListeners + 1, registeredCount())

        val source = mock(Inventory::class.java)
        `when`(source.type).thenReturn(InventoryType.HOPPER)
        val event = mock(InventoryMoveItemEvent::class.java)
        `when`(event.source).thenReturn(source)
        optimizer.onHopperMove(event)
        verify(event).setCancelled(true)

        // Inside hysteresis band: stays registered.
        optimizer.updateThrottling(16.5)
        assertTrue(optimizer.isThrottling)
        assertEquals(initialListeners + 1, registeredCount())

        // Above recovery threshold: unregisters so Paper keeps its fast path.
        optimizer.updateThrottling(17.5)
        assertFalse(optimizer.isThrottling)
        assertEquals(initialListeners, registeredCount())

        // Re-enable and verify disable() unregisters.
        optimizer.updateThrottling(14.0)
        assertTrue(optimizer.isThrottling)
        assertEquals(initialListeners + 1, registeredCount())
        configure("hopper-optimizer.enabled", false)
        optimizer.updateThrottling(14.0)
        assertFalse(optimizer.isThrottling)
        assertEquals(initialListeners, registeredCount())
    }
}
