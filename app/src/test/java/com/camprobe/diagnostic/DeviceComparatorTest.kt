package com.camprobe.diagnostic

import com.camprobe.diagnostic.data.local.DeviceEntity
import com.camprobe.diagnostic.data.local.FindingEntity
import com.camprobe.diagnostic.data.local.GattRecordEntity
import com.camprobe.diagnostic.scanner.DeviceComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DeviceComparatorTest {
    private fun device(id: Long, name: String, mfr: String? = null, model: String? = null, ble: String? = null) = DeviceEntity(
        id = id, sessionId = 1, friendlyName = name, manufacturer = mfr, model = model, bluetoothId = ble, bluetoothName = ble
    )
    private fun gatt(deviceId: Long, service: String) = GattRecordEntity(
        sessionId = 1, deviceId = deviceId, address = "AA", serviceUuid = service, characteristicUuid = "char-$service",
        properties = "READ", readable = true, writable = false, notifiable = false, cccdPresent = false
    )
    private fun finding(deviceId: Long, protocol: String) = FindingEntity(sessionId = 1, deviceId = deviceId, protocol = protocol, status = "CONFIRMED")

    @Test fun sameBleNameAloneIsNotEnough() {
        val a = device(1, "A", ble = "CAM_4SFH05250526")
        val b = device(2, "B", ble = "CAM_4SFH05250526")
        val r = DeviceComparator.compare(a, b, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptySet(), emptySet())
        assertEquals("INSUFFICIENT_EVIDENCE", r.verdict)
        assertEquals(5, r.score)
    }

    @Test fun sameModelAndGattSuggestsSameFamily() {
        val a = device(1, "A", mfr = "Acme", model = "E27", ble = "CAM_A")
        val b = device(2, "B", mfr = "Acme", model = "E27", ble = "CAM_B")
        val g = listOf("0000a201-0000-1000-8000-00805f9b34fb", "0000a202-0000-1000-8000-00805f9b34fb")
        val r = DeviceComparator.compare(
            a, b, emptyList(), emptyList(),
            g.map { gatt(1, it) }, g.map { gatt(2, it) },
            listOf(finding(1, "RTSP")), listOf(finding(2, "RTSP")), setOf(554, 80), setOf(554, 80)
        )
        assertEquals("SAME_FAMILY_PROBABLE", r.verdict)
        assertNotEquals(0, r.score)
    }

    @Test fun differentModelIsDifferentProfile() {
        val a = device(1, "A", mfr = "Acme", model = "E27")
        val b = device(2, "B", mfr = "Other", model = "X1")
        val r = DeviceComparator.compare(a, b, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptySet(), emptySet())
        assertEquals("DIFFERENT_PROFILE", r.verdict)
    }
}
