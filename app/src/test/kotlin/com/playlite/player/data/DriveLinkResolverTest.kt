package com.playlite.player.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveLinkResolverTest {

    @Test
    fun `parseLink recognizes Google Drive folder share link`() {
        val parsed = DriveLinkResolver.parseLink(
            "https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOpQrStUvWxYz012345?usp=sharing"
        )
        assertEquals(DriveLinkResolver.LinkType.DRIVE_FOLDER, parsed.type)
        assertEquals("1AbCdEfGhIjKlMnOpQrStUvWxYz012345", parsed.id)
        assertEquals(
            "https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOpQrStUvWxYz012345",
            parsed.normalizedUrl
        )
    }

    @Test
    fun `extractDriveFileIdFromStreamUrl detects all Google Drive stream URL formats`() {
        assertEquals(
            "1ExampleFileId000000000000000001",
            DriveLinkResolver.extractDriveFileIdFromStreamUrl(
                "https://drive.usercontent.google.com/download?id=1ExampleFileId000000000000000001&export=download&confirm=t"
            )
        )
        assertEquals(
            "1ExampleFileId000000000000000002",
            DriveLinkResolver.extractDriveFileIdFromStreamUrl(
                "https://drive.google.com/file/d/1ExampleFileId000000000000000002/view?usp=sharing"
            )
        )
        assertNull(
            DriveLinkResolver.extractDriveFileIdFromStreamUrl(
                "https://example.com/video.mp4"
            )
        )
        assertNull(
            DriveLinkResolver.extractDriveFileIdFromStreamUrl(
                "content://media/external/video/media/42"
            )
        )
    }

    @Test
    fun `extractConfirmedDownloadUrlFromHtml parses virus scan form regardless of attribute order`() {
        val html = """
            <html><body>
            <form id="download-form" action="https://drive.usercontent.google.com/download" method="get">
                <input value="1ExampleFileId000000000000000001" name="id" type="hidden">
                <input type="hidden" name="export" value="download">
                <input type="hidden" name="confirm" value="t">
                <input name="uuid" value="abcd-1234-efgh" type="hidden">
            </form>
            </body></html>
        """.trimIndent()

        val confirmed = DriveLinkResolver.extractConfirmedDownloadUrlFromHtml(
            "1ExampleFileId000000000000000001",
            html
        )
        assertNotNull(confirmed)
        assertTrue(confirmed!!.startsWith("https://drive.usercontent.google.com/download?"))
        assertTrue(confirmed.contains("id=1ExampleFileId000000000000000001"))
        assertTrue(confirmed.contains("confirm=t"))
        assertTrue(confirmed.contains("uuid=abcd-1234-efgh"))
    }

    @Test
    fun `isSafeExternalHttpsUrl blocks non-https and SSRF targets`() {
        assertTrue(DriveLinkResolver.isSafeExternalHttpsUrl("https://drive.usercontent.google.com/download?id=123"))
        assertFalse(DriveLinkResolver.isSafeExternalHttpsUrl("http://drive.google.com/file/d/123"))
        assertFalse(DriveLinkResolver.isSafeExternalHttpsUrl("https://localhost/secret"))
        assertFalse(DriveLinkResolver.isSafeExternalHttpsUrl("https://127.0.0.1/admin"))
        assertFalse(DriveLinkResolver.isSafeExternalHttpsUrl("https://169.254.169.254/latest/meta-data"))
        assertFalse(DriveLinkResolver.isSafeExternalHttpsUrl("https://192.168.1.1/router"))
        assertFalse(DriveLinkResolver.isSafeExternalHttpsUrl("https://10.0.0.1/internal"))
        assertFalse(DriveLinkResolver.isSafeExternalHttpsUrl("https://172.16.0.5/internal"))
    }
}
