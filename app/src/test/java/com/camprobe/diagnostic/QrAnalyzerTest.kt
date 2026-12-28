package com.camprobe.diagnostic

import com.camprobe.diagnostic.scanner.QrAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrAnalyzerTest {
    @Test fun jsonRedactsSecretsAndExtractsIdentifiers() {
        val raw = """{"device_id":"CAM-4SFH05250526","model":"E27-Cam","brand":"AcmeCam","password":"super-secret","wifi":{"ssid":"MiCasa","token":"abc123"}}"""
        val r = QrAnalyzer.analyze(raw)
        assertEquals("json", r.format)
        assertEquals("E27-Cam", r.model)
        assertEquals("AcmeCam", r.manufacturer)
        assertTrue(r.identifiers.contains("CAM-4SFH05250526"))
        assertFalse(r.rawRedacted.contains("super-secret"))
        assertFalse(r.fieldsJson.contains("abc123"))
        assertTrue(r.fieldsJson.contains("***REDACTADO***"))
        assertEquals("HIGH", r.confidence)
        assertEquals(64, r.sha256.length)
    }

    @Test fun wifiQrRedactsPassword() {
        val r = QrAnalyzer.analyze("WIFI:T:WPA;S:CamaraAP;P:MiClaveSecreta;H:false;;")
        assertEquals("wifi_qr", r.format)
        assertFalse(r.rawRedacted.contains("MiClaveSecreta"))
        assertTrue(r.fields.any { it.key == "S" && it.value == "CamaraAP" })
        assertTrue(r.fields.any { it.key == "P" && it.value.contains("REDACTADO") && it.sensitive })
    }

    @Test fun urlTokenIsRedactedButHostKept() {
        val r = QrAnalyzer.analyze("https://user:pass@example.com/setup?device_id=CAM12345&token=secretvalue")
        assertEquals("url", r.format)
        assertTrue(r.rawRedacted.contains("example.com"))
        assertTrue(r.rawRedacted.contains("device_id=CAM12345"))
        assertFalse(r.rawRedacted.contains("secretvalue"))
        assertFalse(r.rawRedacted.contains("pass@"))
    }

    @Test fun plainTextDetectsMacAndDoesNotExposePassword() {
        val r = QrAnalyzer.analyze("password=hunter2; mac=AA:BB:CC:DD:EE:FF; serial=SN12345678")
        assertEquals("key_value", r.format)
        assertFalse(r.rawRedacted.contains("hunter2"))
        assertTrue(r.identifiers.any { it.equals("AA:BB:CC:DD:EE:FF", true) })
        assertNotNull(r.sha256)
    }
}
