package io.github.clovercmd.clovbilling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClovBillingLogicTest {
    @Test fun parseQrMultiHost() {
        val pairing = SmartBillingLogic.parseQr(
            "clovbilling://pair?hosts=10.0.0.9,22.22.22.252&host=22.22.22.252&port=8766&code=123456&bridge=abc&name=Kasir"
        )
        assertNotNull(pairing)
        assertEquals(listOf("10.0.0.9", "22.22.22.252"), pairing!!.hosts)
        assertEquals(8766, pairing.port)
    }

    @Test fun parseQrRejectsForeign() {
        assertNull(SmartBillingLogic.parseQr("warnetku://pair?host=1.2.3.4&code=123456"))
        assertNull(SmartBillingLogic.parseQr("clovbilling://pair?host=1.2.3.4&code=12"))
    }

    @Test fun parseSnapshotWithHistory() {
        val snapshot = SmartBillingLogic.parseSnapshot(
            """{"source":"smart_billing","revenueToday":64000,"transactionsToday":18,
               "pcs":[{"id":"1","name":"PC 1","status":"active","remainingSeconds":600}],
               "transactions":[{"at":"2026-12-31T10:00:00+07:00","pc":"PC 1","description":"Mulai","amount":3000}]}"""
        )
        assertTrue(snapshot.isLive)
        assertEquals(64000L, snapshot.revenueToday)
        assertEquals(1, snapshot.transactions.size)
        assertEquals(3000L, snapshot.transactions[0].amount)
    }

    @Test fun simulationCommands() {
        val before = LocalSimulation.snapshot()
        assertEquals(7, before.pcs.size)
        LocalSimulation.command(PcCommand.START, "PC 3", 60, "")
        val after = LocalSimulation.snapshot()
        assertEquals("active", after.pcs.first { it.name == "PC 3" }.status)
        assertEquals(before.revenueToday + 3000, after.revenueToday)
        LocalSimulation.command(PcCommand.STOP, "PC 3", 0, "")
        assertEquals("free", LocalSimulation.snapshot().pcs.first { it.name == "PC 3" }.status)
    }

    @Test fun formatting() {
        assertEquals("Rp64.000", rupiah(64000))
        assertEquals("10:00", remainingLabel(600))
        assertEquals("1:30:00", remainingLabel(5400))
    }
}
