package com.camprobe.diagnostic

import com.camprobe.diagnostic.scanner.HlsProbe
import com.camprobe.diagnostic.scanner.MdnsProbe
import com.camprobe.diagnostic.scanner.MdnsRecord
import com.camprobe.diagnostic.scanner.SdpParser
import com.camprobe.diagnostic.scanner.SsdpProbe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class AdvancedProbesTest {
    @Test fun parsesSsdpResponse() {
        val raw = "HTTP/1.1 200 OK\r\nST: urn:schemas-upnp-org:device:Basic:1\r\nUSN: uuid:abc::urn:schemas-upnp-org:device:Basic:1\r\nSERVER: Linux/3.10 UPnP/1.0 Test/1.0\r\nLOCATION: http://192.168.1.50:80/desc.xml\r\n\r\n"
        val s = SsdpProbe.parseResponse(raw, "192.168.1.50")
        assertNotNull(s)
        assertEquals("192.168.1.50", s!!.sourceIp)
        assertTrue(s.location!!.endsWith("/desc.xml"))
        assertEquals("urn:schemas-upnp-org:device:Basic:1", s.st)
    }

    @Test fun parsesSdpCodecsAndAudio() {
        val sdp = "v=0\r\ns=Cam\r\nm=video 0 RTP/AVP 96\r\na=rtpmap:96 H264/90000\r\na=framesize:96 1920-1080\r\na=control:track1\r\nm=audio 0 RTP/AVP 97\r\na=rtpmap:97 PCMA/8000\r\n"
        val s = SdpParser.parse(sdp)
        assertTrue(s.hasVideo)
        assertTrue(s.hasAudio)
        assertEquals(listOf("H264"), s.videoCodecs)
        assertEquals(listOf("PCMA"), s.audioCodecs)
        assertEquals("1920-1080", s.resolution)
    }

    @Test fun parsesHlsPlaylist() {
        val hls = "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=1280x720,CODECS=\"avc1.4d401f,mp4a.40.2\"\nchunk.m3u8\n"
        val r = HlsProbe.parsePlaylist(hls)
        assertTrue(r.confirmed)
        assertEquals("1280x720", r.resolution)
        assertEquals("avc1.4d401f,mp4a.40.2", r.codecs)
        assertFalse(HlsProbe.parsePlaylist("<html>no</html>").confirmed)
    }

    @Test fun parsesMdnsRecords() {
        val services = MdnsProbe.toServices(
            listOf(
                MdnsRecord(name = "_services._dns-sd._udp.local", type = 12, value = "_rtsp._tcp.local"),
                MdnsRecord(name = "_rtsp._tcp.local", type = 12, value = "cam1._rtsp._tcp.local"),
                MdnsRecord(name = "cam1._rtsp._tcp.local", type = 33, port = 554, target = "cam1.local"),
                MdnsRecord(name = "cam1.local", type = 1, address = "192.168.1.50"),
                MdnsRecord(name = "cam1._rtsp._tcp.local", type = 16, txt = "path=/live")
            )
        )
        assertEquals(1, services.size)
        assertEquals("_rtsp._tcp.local", services[0].serviceType)
        assertEquals(554, services[0].port)
        assertEquals(listOf("192.168.1.50"), services[0].addresses)
        assertEquals("path=/live", services[0].txt)
    }

    @Test fun parsesDnsWireResponse() {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0, 0, 0x84.toByte(), 0, 0, 0, 0, 1, 0, 0, 0, 0))
        fun writeName(target: ByteArrayOutputStream, name: String) {
            name.split('.').forEach { l -> target.write(l.length); target.write(l.toByteArray()) }
            target.write(0)
        }
        writeName(out, "_http._tcp.local")
        out.write(byteArrayOf(0, 12, 0, 1, 0, 0, 0, 120))
        val rdata = ByteArrayOutputStream().also { writeName(it, "cam1.local") }.toByteArray()
        out.write(byteArrayOf((rdata.size shr 8).toByte(), (rdata.size and 0xFF).toByte()))
        out.write(rdata)
        val bytes = out.toByteArray()
        val records = MdnsProbe.parseDnsResponse(bytes, bytes.size)
        assertTrue(records.any { it.type == 12 && it.value == "cam1.local" })
    }
}
