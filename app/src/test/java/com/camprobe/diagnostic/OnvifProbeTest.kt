package com.camprobe.diagnostic

import com.camprobe.diagnostic.domain.model.OnvifCredentials
import com.camprobe.diagnostic.scanner.OnvifProbe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnvifProbeTest {
    @Test fun parsesWsDiscoveryProbeMatch() {
        val xml = """<?xml version="1.0"?>
<s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope" xmlns:a="http://schemas.xmlsoap.org/ws/2004/08/addressing" xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery">
<s:Header><a:Action>http://schemas.xmlsoap.org/ws/2005/04/discovery/ProbeMatches</a:Action></s:Header>
<s:Body><d:ProbeMatches><d:ProbeMatch><a:EndpointReference><a:Address>urn:uuid:1234</a:Address></a:EndpointReference>
<d:Types>dn:NetworkVideoTransmitter</d:Types>
<d:Scopes>onvif://www.onvif.org/type/video_encoder onvif://www.onvif.org/name/TestCam</d:Scopes>
<d:XAddrs>http://192.168.1.50/onvif/device_service http://192.168.1.50:8080/onvif/device_service</d:XAddrs>
</d:ProbeMatch></d:ProbeMatches></s:Body></s:Envelope>"""
        val d = OnvifProbe.parseDiscoveryResponse(xml, "192.168.1.50")
        assertNotNull(d)
        assertEquals("192.168.1.50", d!!.sourceIp)
        assertEquals(2, d.xaddrs.size)
        assertTrue(d.xaddrs[0].endsWith("/onvif/device_service"))
        assertTrue(d.types?.contains("NetworkVideoTransmitter") == true)
        assertTrue(d.scopes?.contains("TestCam") == true)
    }

    @Test fun ignoresUnrelatedDiscoveryTraffic() {
        assertNull(OnvifProbe.parseDiscoveryResponse("<html>not ws-discovery</html>", "192.168.1.1"))
    }

    @Test fun parsesDeviceInformationFields() {
        val xml = """<tds:GetDeviceInformationResponse xmlns:tds="http://www.onvif.org/ver10/device/wsdl">
<tds:Manufacturer>AcmeCam</tds:Manufacturer><tds:Model>AC-100</tds:Model>
<tds:FirmwareVersion>1.2.3</tds:FirmwareVersion><tds:SerialNumber>SN123</tds:SerialNumber>
<tds:HardwareId>HW-1</tds:HardwareId></tds:GetDeviceInformationResponse>"""
        val info = OnvifProbe.parseDeviceInformation(xml)
        assertEquals("AcmeCam", info.manufacturer)
        assertEquals("AC-100", info.model)
        assertEquals("1.2.3", info.firmware)
        assertEquals("SN123", info.serialNumber)
        assertEquals("HW-1", info.hardwareId)
    }

    @Test fun parsesMediaXaddrProfilesAndStreamUri() {
        val caps = """<tds:GetCapabilitiesResponse xmlns:tds="http://www.onvif.org/ver10/device/wsdl"><tds:Capabilities><tt:Media xmlns:tt="http://www.onvif.org/ver10/media/wsdl"><tt:XAddr>http://192.168.1.50/onvif/media_service</tt:XAddr></tt:Media></tds:Capabilities></tds:GetCapabilitiesResponse>"""
        assertEquals("http://192.168.1.50/onvif/media_service", OnvifProbe.parseMediaXaddr(caps))
        val profiles = """<trt:GetProfilesResponse xmlns:trt="http://www.onvif.org/ver10/media/wsdl"><trt:Profiles token="profile_1" fixed="true"><trt:Name>main</trt:Name></trt:Profiles></trt:GetProfilesResponse>"""
        assertEquals(listOf("profile_1"), OnvifProbe.parseProfileTokens(profiles))
        val stream = """<trt:GetStreamUriResponse xmlns:trt="http://www.onvif.org/ver10/media/wsdl"><trt:MediaUri><tt:Uri>rtsp://192.168.1.50:554/live</tt:Uri></tt:MediaUri></trt:GetStreamUriResponse>"""
        assertEquals("rtsp://192.168.1.50:554/live", OnvifProbe.parseStreamUri(stream))
    }

    @Test fun buildsBasicAndDigestAuthorization() {
        val basic = OnvifProbe.buildAuthorization("Basic realm=\"cam\"", "http://192.168.1.5/onvif/device_service", "POST", OnvifCredentials("admin", "secret"))
        assertEquals("Basic YWRtaW46c2VjcmV0", basic)
        val digest = OnvifProbe.buildAuthorization(
            "Digest realm=\"cam\", qop=\"auth\", nonce=\"abc123\", opaque=\"op1\"",
            "http://192.168.1.5/onvif/device_service", "POST", OnvifCredentials("admin", "secret")
        )
        assertNotNull(digest)
        assertTrue(digest!!.startsWith("Digest "))
        assertTrue(digest.contains("username=\"admin\""))
        assertTrue(digest.contains("uri=\"/onvif/device_service\""))
        assertTrue(digest.contains("response=\""))
        assertTrue(digest.contains("qop=auth"))
    }
}
