package com.th3web.lean.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferVerdictTest {
    @Test
    fun aFullDownloadLeavesTheVerdictToTheUpload() {
        assertNull(TransferVerdict.ofDownload(TransferCheck.DOWNLOAD_BYTES, TransferCheck.DOWNLOAD_BYTES))
    }

    @Test
    fun aDownloadThatStopsShortIsACutNotADeadServer() {
        assertEquals(TransferVerdict.Cut, TransferVerdict.ofDownload(16 * 1024, TransferCheck.DOWNLOAD_BYTES))
    }

    @Test
    fun nothingAtAllIsAFailure() {
        assertEquals(TransferVerdict.Failed, TransferVerdict.ofDownload(0, TransferCheck.DOWNLOAD_BYTES))
    }

    @Test
    fun theDownloadIsBigEnoughToGetPastACutAtTwentyKilobytes() {
        assertTrue(TransferCheck.DOWNLOAD_BYTES > 32 * 1024)
        assertTrue(TransferCheck.UPLOAD_BYTES >= 32 * 1024)
    }
}
